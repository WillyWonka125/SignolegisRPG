package io.github.willywonka125.SignolegisRPG.worldgen.config;

/**
 * A configurable kind of settlement (hamlet, village, town, city, ruins...).
 *
 * @param name             config key, shown by /swg
 * @param style            architecture / street style
 * @param weight           relative chance among types
 * @param minRadius        radius in chunks (inclusive)
 * @param maxRadius        radius in chunks (inclusive)
 * @param streetLineChance chance that each chunk grid line inside the settlement becomes a street
 * @param segmentKeep      chance that each chunk-long segment of a chosen street line is kept (organic gaps)
 * @param mainAxes         1 = one main east-west street, 2 = cross of main streets
 * @param buildingChance   chance that a lot next to a street gets buildings
 * @param ruined           abandoned: decayed buildings, overgrown streets, no villagers
 * @param integrity        for ruined settlements, fraction of blocks that survive (0..1)
 * @param fields           how much of the free land in the settlement's outer ring becomes fields,
 *                         pastures and orchards (0..1)
 */
public record SettlementType(
        String name,
        Style style,
        int weight,
        int minRadius,
        int maxRadius,
        double streetLineChance,
        double segmentKeep,
        int mainAxes,
        double buildingChance,
        boolean ruined,
        double integrity,
        double fields) {
}
