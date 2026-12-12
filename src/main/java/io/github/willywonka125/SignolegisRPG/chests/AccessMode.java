package io.github.willywonka125.SignolegisRPG.chests;

/**
 * Who may open a registered chest. GIVER: a generated quest giver's chest (access.giver = its giver key,
 * e.g. "npc:12"); it opens for a player once they've finished every quest that giver offers right now.
 */
public enum AccessMode { ANYONE, GROUP, PERMISSION, GIVER }
