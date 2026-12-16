package io.github.willywonka125.SignolegisRPG.worldgen.api;

/** Kinds of generated points of interest. */
public enum PoiKind {
    // Settlement buildings
    HOUSE, INN, LIBRARY, SHOP, APARTMENT, WAREHOUSE, CHURCH, BLACKSMITH, BARN, MARKET_HALL, TOWER, MONUMENT,
    FARM, PARK, PLAZA,
    /** City castle (keep, courtyard, curtain wall). */
    CASTLE,
    /** Gate in a town wall or palisade. */
    GATEHOUSE,
    /** Fenced back garden. */
    GARDEN,
    /** Lone ruined cottage or watchtower in the wilderness. */
    RUIN,
    /** Surface crypt entrance with a stairway down to a dungeon. */
    DUNGEON_ENTRANCE,
    /** The grandest house in a town or city ("the master's chateau"). Towns and cities only. */
    MANOR,
    /** A capitol's great church, with twin towers. */
    CATHEDRAL,
    /** A capitol's palace (in place of a city's castle). */
    PALACE,
    BAKERY, STABLE,
    /** Town watch: bunks, weapon racks and the watch captain. */
    GUARDHOUSE,
    APOTHECARY,
    /** Waterfront fishery with a pier, in settlements by water. */
    DOCK,

    // Data-driven buildings (buildings/*.yml; a file's kind: must be one of these)
    TAVERN, ALEHOUSE, GENERAL_STORE, BUTCHER, FISHMONGER, ARMORER, WEAPONSMITH, TAILOR, COBBLER, JEWELER, CHANDLER,
    COOPER, TANNER, DYER, CLOTH_MERCHANT, TOWN_HALL, GUILDHALL, COURTHOUSE, TREASURY, CUSTOMS_HOUSE, PRISON, TOLLHOUSE,
    CHAPEL, MONASTERY, ABBEY, CONVENT, SCRIPTORIUM, SCHOOLHOUSE, MERCHANTS_HOUSE, BOARDING_HOUSE, BATHHOUSE, DORMITORY,
    NOBLE_ESTATE, SERVANTS_QUARTERS, KEEP, BARRACKS, ARMORY, ARSENAL, TRAINING_GROUNDS, SIEGE_WORKSHOP, WATERMILL, MILL,
    GRANARY, BREWERY, WINERY, SMOKEHOUSE, SLAUGHTERHOUSE, POTTERY, GLASSWORKS, FOUNDRY, LUMBER_MILL, QUARRY, HOSPITAL,
    LEPER_HOUSE, ALMONRY, WELL, LAUNDRY, HOSPICE, FIRE_WATCH, LATRINE, PESTHOUSE, BARBER_SURGEON,

    // Countryside sites (see CountrysideInfo)
    ROADSIDE_INN, FARMSTEAD, FARM_FIELD, WINDMILL, COTTAGE, WIZARD_TOWER, SHRINE, LOOKOUT, STONE_CIRCLE, GRAVEYARD,
    MINE, BANDIT_CAMP,

    /**
     * A volcano (see {@link VolcanoInfo}): recorded once, when the chunk at the crater's centre
     * generates. Anchors: ENTRANCE per lava tube mouth, QUEST_GIVER and LOOKOUT at the rim shrine,
     * BOSS_SPAWN on the magma chamber island, HIDING_SPOT at the tube alcove chests.
     */
    VOLCANO,
    /** A colossal hollow tree with a stair up to a balcony (see /swg find world_tree). */
    WORLD_TREE
}
