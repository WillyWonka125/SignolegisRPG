package io.github.willywonka125.SignolegisRPG.worldgen.api;

/** Whether a countryside site (or volcano / world tree) has been built. See {@link SettlementsAPI#siteState}. */
public enum SiteState {
    /** Its chunk hasn't generated yet (or generated before v0.10.0 without being built). */
    PLANNED,
    /** Generated: it has points of interest ({@link SettlementsAPI#poisOfSite}). */
    BUILT,
    /** Its chunk generated but the site couldn't be built (ground too steep or wet, or next to a cave mouth). */
    FAILED
}
