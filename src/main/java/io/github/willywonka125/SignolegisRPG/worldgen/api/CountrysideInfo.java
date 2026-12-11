package io.github.willywonka125.SignolegisRPG.worldgen.api;

import java.util.UUID;

/**
 * A countryside site between settlements: roadside inn, farmstead, windmill, woodcutter's cottage,
 * wizard's tower, shrine, lookout, stone circle, graveyard, mine, bandit camp or ruin. Planned from
 * the seed, so known before generation. A site can still fail to build if its ground turns out
 * unsuitable (too steep or wet); once its chunk generated, {@link SettlementsAPI#pois} style queries
 * return its points of interest (with {@link PoiInfo#siteId()} equal to this id).
 *
 * @param type    "inn", "farmstead", "windmill", "cottage", "wizard_tower", "shrine", "lookout",
 *                "stone_circle", "graveyard", "mine", "bandit_camp" or "ruin"
 * @param centerX block X at the centre of the site's chunk
 * @param centerZ block Z at the centre of the site's chunk
 */
public record CountrysideInfo(long id, String type, String name, UUID worldId, int centerX, int centerZ) {}
