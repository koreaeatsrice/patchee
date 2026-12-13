#!/usr/bin/env bash
# Runs on the game box, as root, called by .github/workflows/deploy-spt.yml.
#
# In plain English, in order:
#   1. reads the live patchee jar names and counts the players
#   2. drops the new jar, then renames every older live jar to .bak-<UTC stamp>
#   3. when nobody is playing: turns the mod's self-test on, restarts that one AMP
#      instance, and waits up to PROBE_TIMEOUT seconds for "[SelfTest] result: ... 0 failed"
#   4. when the self-test fails: puts the previous jar back, restarts, and waits for the
#      previous jar to come up again
#
# Exit codes: 0  dropped, restarted, self-test green
#             10 dropped, restart skipped (players online, or the count could not be read)
#             1  failed, rolled back; or the rollback itself failed
#
# Which log is which on a 1.7.10 server: logs/fml-server-latest.log is recreated each boot
# and carries the mod loader line, DEBUG level, "Examining file <jar> for potential mods"
# (printed once for every jar in mods/); logs/latest.log carries the
# player lines ("logged in with entity id", "lost connection: ") and "Done (". Neither one
# has the other's lines, so each check reads the file that actually holds its line.
#
# This script only ever touches the instance it is told about, and it refuses the production
# instance name outright.

set -euo pipefail

INSTANCE=""
JAR_SRC=""
JAR_NAME=""
WANT_SHA=""
PROBE_TIMEOUT="${SPT_PROBE_TIMEOUT:-300}"

usage() {
  echo "usage: $0 --instance NAME --jar PATH --jar-name NAME --sha HEX" >&2
  exit 2
}

while [ "$#" -gt 0 ]; do
  case "$1" in
    --instance) INSTANCE="$2"; shift 2 ;;
    --jar) JAR_SRC="$2"; shift 2 ;;
    --jar-name) JAR_NAME="$2"; shift 2 ;;
    --sha) WANT_SHA="$2"; shift 2 ;;
    *) usage ;;
  esac
done

[ -n "$INSTANCE" ] && [ -n "$JAR_SRC" ] && [ -n "$JAR_NAME" ] && [ -n "$WANT_SHA" ] || usage
[ -f "$JAR_SRC" ] || { echo "ERROR: $JAR_SRC is not a file"; exit 2; }

# This script is only for the test instance. A mistyped SPT_INSTANCE must not be able to
# restart the production server and flip its config, so the production name is refused.
PROD_INSTANCE="${PROD_INSTANCE:-GTNH}"
if [ "$INSTANCE" = "$PROD_INSTANCE" ]; then
  echo "ERROR: refusing to run against $INSTANCE, which is the production instance"
  exit 1
fi

BASE="/home/amp/.ampdata/instances/$INSTANCE/Minecraft"
MODS="$BASE/mods"
LOG="$BASE/logs/fml-server-latest.log"
VLOG="$BASE/logs/latest.log"
CFG="$BASE/config/patchee.cfg"
STAMP=$(date -u +%Y%m%dT%H%M%SZ)

log() { echo "[spt-deploy] $*"; }

[ -d "$MODS" ] || { echo "ERROR: $MODS does not exist"; exit 1; }

# One exit hook for the whole run: put the self-test flag back if this run changed it, and
# never leave the staging directory behind.
CHANGED_FLAG=0
restore_flag() {
  if [ "$CHANGED_FLAG" = "1" ] && [ -f "$CFG.ci-bak" ]; then
    mv -f "$CFG.ci-bak" "$CFG"
    log "self-test flag restored to false"
  fi
  rmdir "$BASE/.ci-staging" 2>/dev/null || true
}
trap restore_flag EXIT

# up, down, or unknown. `ampinstmgr status <name>` ignores the name and prints the whole
# table, so the table is read once, the "Up" column is located from its header, and the
# exact first column is matched. Only a known marker counts: a tick is up, an empty cell or
# a cross is down (AMP 2.8 prints an empty cell for a stopped instance), and anything else -
# a changed table, a moved column - is unknown, which means the caller does not restart.
instance_state() {
  local out row col
  out=$(su -l amp -s /bin/bash -c "ampinstmgr status" 2>/dev/null) || true
  if [ -z "${out:-}" ]; then
    echo unknown
    return
  fi
  col=$(printf '%s\n' "$out" | grep -m1 '│' | grep -m1 'Up' | awk -F'│' '
    { for (i = 1; i <= NF; i++) { c = $i; gsub(/^[ \t]+|[ \t]+$/, "", c); if (c == "Up") { print i; exit } } }' || true)
  if [ -z "${col:-}" ]; then
    echo unknown
    return
  fi
  row=$(printf '%s\n' "$out" | awk -F'│' -v name="$INSTANCE" -v col="$col" '
    {
      n = $1
      gsub(/^[ \t]+|[ \t]+$/, "", n)
      if (n == name) {
        u = $col
        gsub(/[ \t]/, "", u)
        if (u == "✓") print "up"
        else if (u == "" || u == "✗" || u == "✘" || u == "✖") print "down"
        else print "unknown"
        exit
      }
    }')
  echo "${row:-unknown}"
}

# The count of players on this instance, from logs/latest.log only:
#   joins  - "logged in with entity id"
#   leaves - "lost connection: "
# counted after the last "Starting minecraft server" line, so a log that has rotated past
# this boot cannot produce a number. A stopped instance has no players. The helper script
# is the owner's convention and wins when it exists. Anything unprovable is "unknown", and
# the caller then does not restart.
player_count() {
  local state helper count start joined left balance done_lines
  state=$(instance_state)
  case "$state" in
    down) echo 0; return ;;
    up) ;;
    *) echo unknown; return ;;
  esac
  for helper in /home/amp/findplayer.sh /usr/local/bin/findplayer.sh /usr/local/sbin/findplayer.sh; do
    if [ -x "$helper" ]; then
      count=$("$helper" "$INSTANCE" 2>/dev/null | grep -oE '[0-9]+' | tail -1 || true)
      if [ -n "${count:-}" ]; then
        echo "$count"
        return
      fi
    fi
  done
  if [ ! -r "$VLOG" ]; then
    echo unknown
    return
  fi
  start=$(grep -n "Starting minecraft server" "$VLOG" 2>/dev/null | tail -1 | cut -d: -f1 || true)
  if [ -z "${start:-}" ]; then
    # The log rotated past the start of this boot, so the balance cannot be trusted.
    echo unknown
    return
  fi
  joined=$(tail -n +"$start" "$VLOG" | grep -c 'logged in with entity id' || true)
  left=$(tail -n +"$start" "$VLOG" | grep -c 'lost connection: ' || true)
  done_lines=$(tail -n +"$start" "$VLOG" | grep -c 'Done (' || true)
  if [ "${done_lines:-0}" -lt 1 ]; then
    echo unknown
    return
  fi
  balance=$(( ${joined:-0} - ${left:-0} ))
  if [ "$balance" -lt 0 ]; then
    # A failed login writes "lost connection" with no join. The balance then proves
    # nothing, so the answer is unknown and the restart is skipped.
    echo unknown
    return
  fi
  echo "$balance"
}

restart_instance() {
  log "restarting AMP instance $INSTANCE"
  su -l amp -s /bin/bash -c "ampinstmgr -r '$INSTANCE'"
}

# Moves the per-boot log aside so the next boot writes a file that we know is new. The
# server recreates it at startup, so the file appearing again is the proof of a new boot -
# no size or timestamp guessing.
rotate_log() {
  local label="${1:-boot}"
  if [ -f "$LOG" ]; then
    mv "$LOG" "$LOG.prev-$STAMP-$label"
    log "moved the previous log to $(basename "$LOG").prev-$STAMP-$label"
  fi
}

# Waits for the new boot, then for the named jar to appear in it: the DEBUG line
# "Examining file <jar> for potential mods" in logs/fml-server-latest.log. With a self-test
# it also waits for a result line, and fails unless the result is "0 failed". An empty jar
# means "no patchee expected": the check is then only that the server came back.
probe() {
  local jar="$1" want_selftest="$2" waited=0 fresh=0 result
  log "waiting for a new boot and $jar to appear (up to ${PROBE_TIMEOUT}s, self-test=$want_selftest)"
  while [ "$waited" -lt "$PROBE_TIMEOUT" ]; do
    if [ "$fresh" = 0 ] && [ -f "$LOG" ]; then
      fresh=1
      log "new boot detected"
    fi
    if [ "$fresh" = 1 ]; then
      if [ -z "$jar" ]; then
        if grep -q "Forge Mod Loader" "$LOG" 2>/dev/null; then
          log "booted with no patchee jar"
          return 0
        fi
      elif grep -qF "Examining file $jar for potential mods" "$LOG" 2>/dev/null; then
        if [ "$want_selftest" != "yes" ]; then
          log "loaded: found the DEBUG line \"Examining file $jar for potential mods\""
          return 0
        fi
        result=$(grep "\[SelfTest\] result:" "$LOG" 2>/dev/null | tail -1 || true)
        if [ -n "${result:-}" ]; then
          echo "$result"
          case "$result" in
            *", 0 failed"*) return 0 ;;
            *)
              echo "ERROR: self-test reported a failure:"
              grep "\[SelfTest\] FAIL" "$LOG" | tail -10 || true
              return 1
              ;;
          esac
        fi
      fi
    fi
    sleep 5
    waited=$(( waited + 5 ))
  done
  echo "ERROR: timed out after ${PROBE_TIMEOUT}s waiting for $jar"
  if [ -f "$LOG" ]; then tail -40 "$LOG"; fi
  return 1
}

# --- 0. repair anything a killed earlier run left behind -------------------------
if [ -f "$CFG.ci-bak" ]; then
  log "a previous run left patchee.cfg.ci-bak; restoring it"
  mv -f "$CFG.ci-bak" "$CFG"
fi
# A killed run can leave a staged copy behind, and 1.7.10 loads any .jar in mods, dot
# prefix or not.
for stray in "$MODS"/.patchee-incoming-*.jar; do
  [ -e "$stray" ] || continue
  rm -f "$stray"
  log "removed a staged copy from an interrupted run: $(basename "$stray")"
done

# --- 1. what is live now, and is it safe to bounce -------------------------------
BEFORE=$(cd "$MODS" && ls -1t patchee-*.jar 2>/dev/null || true)
PREV=$(printf '%s\n' "$BEFORE" | head -1)
BEFORE_LIST=$(printf '%s' "$BEFORE" | tr '\n' ' ')
log "live jars before: ${BEFORE_LIST:-none}"
log "previous jar: ${PREV:-none}"
PLAYERS=$(player_count)
log "players online: $PLAYERS"

# --- 2. stage the new jar, prove its digest, then swap it in ---------------------
# The staged copy waits in .ci-staging, next to mods/ and never inside it: 1.7.10 loads
# any jar it finds in mods/, dot prefix or not, and two jars with the same mod id stop the
# server from starting. The last step is a rename on the same filesystem.
STAGE="$BASE/.ci-staging"
install -d -o amp -g amp -m 755 "$STAGE"
STAGED="$STAGE/patchee-$STAMP.jar"
install -o amp -g amp -m 644 "$JAR_SRC" "$STAGED"
GOT_SHA=$(sha256sum "$STAGED" | cut -d' ' -f1)
log "staged $JAR_NAME sha256=$GOT_SHA"
if [ "$GOT_SHA" != "$WANT_SHA" ]; then
  echo "ERROR: sha256 mismatch after the copy, want $WANT_SHA"
  rm -rf "$STAGE"
  exit 1
fi
# Archive before the swap. A boot in the gap runs without patchee, which is survivable;
# a boot with two patchee jars is not.
if [ -e "$MODS/$JAR_NAME" ]; then
  mv "$MODS/$JAR_NAME" "$MODS/$JAR_NAME.bak-$STAMP"
  log "archived the live jar with the same name: $JAR_NAME -> $JAR_NAME.bak-$STAMP"
fi
while IFS= read -r old; do
  [ -n "$old" ] || continue
  [ "$old" = "$JAR_NAME" ] && continue
  [ -e "$MODS/$old" ] || continue
  mv "$MODS/$old" "$MODS/$old.bak-$STAMP"
  log "archived $old -> $old.bak-$STAMP"
done <<< "$BEFORE"
mv "$STAGED" "$MODS/$JAR_NAME"
rmdir "$STAGE" 2>/dev/null || true

LIVE_COUNT=$(cd "$MODS" && ls -1 patchee-*.jar 2>/dev/null | wc -l || true)
log "live jars after: $LIVE_COUNT"
if [ "$LIVE_COUNT" != "1" ]; then
  echo "ERROR: expected exactly one live patchee jar, found $LIVE_COUNT"
  exit 1
fi

# --- 3. restart only when nobody is playing --------------------------------------
if [ "$PLAYERS" != "0" ]; then
  log "not restarting: player count is '$PLAYERS'"
  log "the new jar is in place and loads on the next restart"
  exit 10
fi
# The count above is a few seconds old. Read it again immediately before the restart.
PLAYERS=$(player_count)
if [ "$PLAYERS" != "0" ]; then
  log "not restarting: player count became '$PLAYERS'"
  exit 10
fi

GATE="ok"
if [ -f "$CFG" ]; then
  if grep -qE '^[[:space:]]*B:runSelfTest=false' "$CFG"; then
    cp -p "$CFG" "$CFG.ci-bak"
    CHANGED_FLAG=1
    sed -i -E 's/^([[:space:]]*)B:runSelfTest=false/\1B:runSelfTest=true/' "$CFG"
    chown --reference="$CFG.ci-bak" "$CFG"
    log "self-test turned on for this boot; the old config is kept at patchee.cfg.ci-bak"
  fi
  grep -qE '^[[:space:]]*B:runSelfTest=true' "$CFG" || GATE="missing"
else
  GATE="missing"
fi

DEPLOY_OK=0
if [ "$GATE" != "ok" ]; then
  # The self-test is the gate, so a jar that can only be copied is not accepted. This is a
  # test instance: failing and rolling back is cheap, and a green run has to mean the
  # patches ran, not that a file has the right name.
  echo "ERROR: the self-test cannot be enabled on $INSTANCE: config/patchee.cfg is missing or has no B:runSelfTest line"
else
  rotate_log deploy
  if restart_instance; then
    if probe "$JAR_NAME" "yes"; then DEPLOY_OK=1; fi
  else
    echo "ERROR: the restart command failed for $INSTANCE"
  fi
fi
if [ "$DEPLOY_OK" = 1 ]; then
  log "deploy green: $JAR_NAME is live on $INSTANCE and the self-test passed"
  exit 0
fi

# --- 4. roll back ----------------------------------------------------------------
echo "ROLLBACK: $JAR_NAME failed its probe; restoring the previous jar"
NOW=$(player_count)
case "$NOW" in
  0) ;;
  unknown)
    log "the player count cannot be read now (log rotated or unreadable); not restarting to roll back"
    exit 1
    ;;
  *)
    log "$NOW player(s) joined while the failed jar was live; not restarting to roll back"
    exit 1
    ;;
esac
mv "$MODS/$JAR_NAME" "$MODS/$JAR_NAME.failed-$STAMP"
RESTORED=""
if [ -n "${PREV:-}" ] && [ -e "$MODS/$PREV.bak-$STAMP" ]; then
  mv "$MODS/$PREV.bak-$STAMP" "$MODS/$PREV"
  RESTORED="$PREV"
  log "restored $PREV"
else
  log "no previous jar to restore; the instance goes back to no patchee"
fi

LIVE_COUNT=$(cd "$MODS" && ls -1 patchee-*.jar 2>/dev/null | wc -l || true)
log "live jars after rollback: $LIVE_COUNT"
if [ "$LIVE_COUNT" -gt 1 ]; then
  echo "ERROR: rollback left $LIVE_COUNT live jars in $MODS"
  exit 1
fi

rotate_log rollback
if restart_instance; then
  if probe "$RESTORED" "no"; then
    log "rollback green: ${RESTORED:-no patchee jar} is live again"
  else
    echo "ERROR: rollback started but ${RESTORED:-the server} did not load"
  fi
else
  echo "ERROR: the rollback restart failed for $INSTANCE"
fi
exit 1
