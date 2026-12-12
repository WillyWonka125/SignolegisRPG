package io.github.willywonka125.SignolegisRPG.integration.places;

/**
 * A building in a settlement, known from its plan before the settlement generates. Likely, not certain:
 * the generator can still skip a building on bad ground.
 *
 * @param kind    building kind in lower case, e.g. "inn", "bakery", "manor", "house" (as {@link PlaceRef#type()})
 * @param name    name, as on its sign ("The Gilded Goose", "Chateau Ashby"; homes: "Ashby house"), or ""
 * @param feature what makes a home recognisable from the street ("red door", "flower boxes"), or "" for non-homes
 * @param x       block x of the spot outside its door
 * @param z       block z of the spot outside its door
 */
public record BuildingRef(String kind, String name, String feature, int x, int z) {
}
