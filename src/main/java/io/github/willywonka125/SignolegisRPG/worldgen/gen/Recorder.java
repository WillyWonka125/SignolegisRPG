package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.AnchorRole;
import io.github.willywonka125.SignolegisRPG.worldgen.api.BlockPos;
import io.github.willywonka125.SignolegisRPG.worldgen.api.LootChestInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiInfo;
import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiKind;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Hash;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Collects the points of interest (with quest anchors and loot chests) generated in one chunk.
 * Not thread-safe; one per chunk population.
 */
public final class Recorder {
    private final UUID worldId;
    private final long seed;
    private final int cx, cz;
    private int seq;
    private final List<PoiInfo> pois = new ArrayList<>(2);

    // Context for loot resolvers and new POIs.
    public String settlementType;
    public long settlementId;
    public long dungeonId;
    public int dungeonTier;
    public String dungeonRoom;
    public long siteId;
    /** Set while rendering a volcano (loot context). */
    public long volcanoId;
    /** Name given to POIs begun while set (countryside sites). */
    public String siteName = "";
    /**
     * Set while recording ruins: nobody lives there and beds and boards have rotted away, so NPC,
     * BED and NOTICE_BOARD anchors are left out.
     */
    public boolean ruined;

    // The POI being built.
    private PoiKind kind;
    private long poiId, poiSettlement, poiDungeon, poiSite;
    private String poiName, poiFeature;
    private BlockPos min, max, entrance;
    private int floorY;
    private List<AnchorInfo> anchors;
    private List<LootChestInfo> chests;

    public Recorder(UUID worldId, long seed, int cx, int cz) {
        this.worldId = worldId;
        this.seed = seed;
        this.cx = cx;
        this.cz = cz;
    }

    public PoiKind kind() {
        return kind;
    }

    /** Id the next POI will get (for deriving names). */
    public long peekId() {
        return Hash.of(seed, cx, cz, 0x9017L + seq);
    }

    public void begin(PoiKind k, long settlement, long dungeon, BlockPos min, BlockPos max, BlockPos entrance, int floorY) {
        begin(k, settlement, dungeon, siteName, min, max, entrance, floorY);
    }

    public void begin(PoiKind k, long settlement, long dungeon, String name, BlockPos min, BlockPos max,
                      BlockPos entrance, int floorY) {
        begin(k, settlement, dungeon, name, "", min, max, entrance, floorY);
    }

    /** @param feature what makes the building recognisable ("red door"); also the entrance anchor's hint */
    public void begin(PoiKind k, long settlement, long dungeon, String name, String feature, BlockPos min, BlockPos max,
                      BlockPos entrance, int floorY) {
        this.kind = k;
        this.poiFeature = feature == null ? "" : feature;
        this.poiId = Hash.of(seed, cx, cz, 0x9017L + seq++);
        this.poiSettlement = settlement;
        this.poiDungeon = dungeon;
        this.poiSite = siteId;
        this.poiName = name == null ? "" : name;
        this.min = min;
        this.max = max;
        this.entrance = entrance;
        this.floorY = floorY;
        this.anchors = new ArrayList<>();
        this.chests = new ArrayList<>(2);
        anchor(AnchorRole.ENTRANCE, entrance.x(), entrance.y(), entrance.z(), poiFeature);
    }

    public void anchor(AnchorRole role, int x, int y, int z, String hint) {
        if (ruined && (role == AnchorRole.NPC || role == AnchorRole.BED || role == AnchorRole.NOTICE_BOARD)) return;
        if (anchors != null) anchors.add(new AnchorInfo(role, new BlockPos(x, y, z), hint == null ? "" : hint, poiId));
    }

    public void chest(int x, int y, int z, String table) {
        if (chests != null) chests.add(new LootChestInfo(new BlockPos(x, y, z), table, poiId, poiDungeon));
    }

    public void end() {
        if (kind == null) return;
        pois.add(new PoiInfo(poiId, kind, worldId, poiSettlement, poiDungeon, poiSite, poiName, poiFeature, min, max, entrance, floorY,
                List.copyOf(anchors), List.copyOf(chests)));
        kind = null;
        anchors = null;
        chests = null;
    }

    public List<PoiInfo> pois() {
        return pois;
    }

    private List<Long> failedSites = List.of();

    /** A countryside site whose chunk this is couldn't be built. */
    public void siteFailed(long siteId) {
        if (failedSites.isEmpty()) failedSites = new ArrayList<>(1);
        failedSites.add(siteId);
    }

    public List<Long> failedSites() {
        return failedSites;
    }
}
