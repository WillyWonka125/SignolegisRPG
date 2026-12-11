package io.github.willywonka125.SignolegisRPG.worldgen.api;

/**
 * Roles of quest anchors: positions inside generated structures where a quest plugin can place
 * NPCs, items, bosses, notices, etc. All anchor positions are air blocks a player can stand in.
 */
public enum AnchorRole {
    /** Just outside a building's door. */
    ENTRANCE,
    /** Open floor space inside a building. */
    INTERIOR,
    /** Next to a bed (someone lives here). */
    BED,
    /** Where a townsperson works; see the hint ("innkeeper", "blacksmith", "priest", ...). */
    NPC,
    /** Central spot of a settlement where quest givers fit naturally (plaza). */
    QUEST_GIVER,
    /** In front of the physical notice board on a plaza; hint gives the board's facing. */
    NOTICE_BOARD,
    /** Centre of a dungeon boss room, on the dais. */
    BOSS_SPAWN,
    /** Top of a watchtower: lookout / guard post. */
    LOOKOUT,
    /** A hidden or out-of-the-way spot suited to hiding a quest item. */
    HIDING_SPOT
}
