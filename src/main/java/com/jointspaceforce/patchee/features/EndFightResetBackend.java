package com.jointspaceforce.patchee.features;

/** The server-side half of {@code /resetendfight}, injected so the rules stay testable. */
public interface EndFightResetBackend {

    boolean heePresent();

    /** Only called when HEE is present. True when a non-dead EntityBossDragon is in DIM1. */
    boolean dragonAlive();

    /** Performs the in-place reset. Throws when nothing could be done. */
    EndFightReset.Report reset() throws Exception;
}
