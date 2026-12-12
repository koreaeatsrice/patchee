#!/usr/bin/env bash
# Runs on the game box, as root, called by .github/workflows/deploy-spt.yml.
#
# In plain English, in order:
#   1. reads the live patchee jar names and counts the players
#   2. drops the new jar, then renames every older live jar to .bak-<UTC stamp>
#   3. when nobody is playing: turns the mod's self-test on, restarts that one AMP
#      instance, and waits up to five minutes for "[SelfTest] result: ... 0 failed"
#   4. when the self-test fails: puts the previous jar back, restarts, and waits for the
#      previous jar to load again
#
# Exit codes: 0  dropped, restarted, self-test green
#             10 dropped, restart skipped (players online, or the count could not be read)
#             1  failed, rolled back; or the rollback itself failed
#
# This script only ever touches the instance it is told about. It never touches GTNH.

set -euo pipefail

INSTANCE=""
JAR_SRC=""
JAR_NAME=""
WANT_SHA=""
PROBE_TIMEOUT=300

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

BASE="/home/amp/.ampdata/instances/$INSTANCE/Minecraft"
MODS="$BASE/mods"
LOG="$BASE/logs/fml-server-latest.log"
CFG="$BASE/config/patchee.cfg"
STAMP=$(date -u +%Y%m%dT%H%M%SZ)

log() { echo "[spt-deploy] $*"; }

[ -d "$MODS" ] || { echo "ERROR: $MODS does not exist"; exit 1; }

instance_running() {
  su -l amp -s /bin/bash -c "ampinstmgr status '$INSTANCE'" 2>/dev/null \
    | grep -F "$INSTANCE" | grep -q '✓'
}

# The count of players on this instance. Zero when the server is down. The helper script
# is the owner's convention; the join/leave balance in this boot's log is the fallback.
# "unknown" means the count cannot be proven, and the caller then does not restart.
player_count() {
  if ! instance_running; then
    echo 0
    return
  fi
  for helper in /home/amp/findplayer.sh /usr/local/bin/findplayer.sh /usr/local/sbin/findplayer.sh; do
    if [ -x "$helper" ]; then
      count=$("$helper" "$INSTANCE" 2>/dev/null | grep -oE '[0-9]+' | tail -1 || true)
      if [ -n "${count:-}" ]; then
        echo "$count"
        return
      fi
    fi
  done
  if [ -r "$LOG" ]; then
    joined=$(grep -c ' joined the game' "$LOG" 2>/dev/null || true)
    left=$(grep -c ' left the game' "$LOG" 2>/dev/null || true)
    balance=$(( ${joined:-0} - ${left:-0} ))
    if [ "$balance" -ge 0 ]; then
      echo "$balance"
      return
    fi
  fi
  echo unknown
}

restart_instance() {
  log "restarting AMP instance $INSTANCE"
  su -l amp -s /bin/bash -c "ampinstmgr -r '$INSTANCE'"
}

# Waits for the named jar to be the last jar Forge examined, so a stale line from an
# earlier boot cannot pass the check. With a self-test it also waits for a result line
# below that, and fails unless the result is "0 failed".
probe() {
  local jar="$1" want_selftest="$2" waited=0 line result
  log "waiting for $jar to load (up to ${PROBE_TIMEOUT}s, self-test=$want_selftest)"
  while [ "$waited" -lt "$PROBE_TIMEOUT" ]; do
    if [ -f "$LOG" ]; then
      line=$(grep -n "Examining .* to load" "$LOG" 2>/dev/null | tail -1 | cut -d: -f1 || true)
      if [ -n "${line:-}" ] && tail -n +"$line" "$LOG" | head -1 | grep -q "Examining $jar to load"; then
        if [ "$want_selftest" != "yes" ]; then
          log "loaded: Examining $jar to load"
          return 0
        fi
        result=$(tail -n +"$line" "$LOG" | grep "\[SelfTest\] result:" | tail -1 || true)
        if [ -n "${result:-}" ]; then
          echo "$result"
          case "$result" in
            *", 0 failed"*) return 0 ;;
            *)
              echo "ERROR: self-test reported a failure:"
              tail -n +"$line" "$LOG" | grep "\[SelfTest\] FAIL" | tail -10 || true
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

# --- 1. what is live now, and is it safe to bounce -------------------------------
BEFORE=$(cd "$MODS" && ls -1 patchee-*.jar 2>/dev/null || true)
log "live jars before: ${BEFORE:-none}"
PLAYERS=$(player_count)
log "players online: $PLAYERS"

# --- 2. drop first, then archive every older live jar ----------------------------
install -o amp -g amp -m 644 "$JAR_SRC" "$MODS/$JAR_NAME"
GOT_SHA=$(sha256sum "$MODS/$JAR_NAME" | cut -d' ' -f1)
log "dropped $JAR_NAME sha256=$GOT_SHA"
if [ "$GOT_SHA" != "$WANT_SHA" ]; then
  echo "ERROR: sha256 mismatch after the copy, want $WANT_SHA"
  rm -f "$MODS/$JAR_NAME"
  exit 1
fi

while IFS= read -r old; do
  [ -n "$old" ] || continue
  [ "$old" = "$JAR_NAME" ] && continue
  [ -e "$MODS/$old" ] || continue
  mv "$MODS/$old" "$MODS/$old.bak-$STAMP"
  log "archived $old -> $old.bak-$STAMP"
done <<< "$BEFORE"

LIVE_COUNT=$(cd "$MODS" && ls -1 patchee-*.jar 2>/dev/null | wc -l)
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

SELFTEST="yes"
CHANGED_FLAG=0
if [ -f "$CFG" ]; then
  if grep -qE '^[[:space:]]*B:runSelfTest=false' "$CFG"; then
    cp -p "$CFG" "$CFG.ci-bak"
    sed -i -E 's/^([[:space:]]*)B:runSelfTest=false/\1B:runSelfTest=true/' "$CFG"
    chown --reference="$CFG.ci-bak" "$CFG"
    CHANGED_FLAG=1
    log "self-test turned on for this boot; the old config is kept at patchee.cfg.ci-bak"
  fi
  grep -qE '^[[:space:]]*B:runSelfTest=true' "$CFG" || SELFTEST="no"
else
  SELFTEST="no"
  log "no config/patchee.cfg; the self-test cannot run, so only the load is checked"
fi

restore_flag() {
  if [ "$CHANGED_FLAG" = "1" ] && [ -f "$CFG.ci-bak" ]; then
    mv -f "$CFG.ci-bak" "$CFG"
    log "self-test flag restored to false"
  fi
}
trap restore_flag EXIT

restart_instance
if probe "$JAR_NAME" "$SELFTEST"; then
  log "deploy green: $JAR_NAME is live on $INSTANCE"
  exit 0
fi

# --- 4. roll back ----------------------------------------------------------------
echo "ROLLBACK: $JAR_NAME failed its probe; restoring the previous jar"
mv "$MODS/$JAR_NAME" "$MODS/$JAR_NAME.failed-$STAMP"
for backup in "$MODS"/patchee-*.jar.bak-"$STAMP"; do
  [ -e "$backup" ] || continue
  restored=$(basename "$backup")
  mv "$backup" "$MODS/${restored%.bak-$STAMP}"
  log "restored ${restored%.bak-$STAMP}"
done

RESTORED=$(cd "$MODS" && ls -1 patchee-*.jar 2>/dev/null | head -1 || true)
if [ -z "${RESTORED:-}" ]; then
  echo "ERROR: rollback left no live jar in $MODS"
  exit 1
fi

restart_instance
if probe "$RESTORED" "no"; then
  log "rollback green: $RESTORED is live again"
else
  echo "ERROR: rollback started but $RESTORED did not load"
fi
exit 1
