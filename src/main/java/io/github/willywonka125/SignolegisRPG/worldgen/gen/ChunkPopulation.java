package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import io.github.willywonka125.SignolegisRPG.worldgen.Metrics;
import io.github.willywonka125.SignolegisRPG.worldgen.Metrics.Phase;
import io.github.willywonka125.SignolegisRPG.worldgen.config.GenConfig;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.CountrysidePlanner;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Dungeon;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.DungeonPlanner;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Road;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Settlement;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementField;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.SettlementPlanner;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.Volcano;
import io.github.willywonka125.SignolegisRPG.worldgen.plan.WorldTree;
import io.github.willywonka125.SignolegisRPG.worldgen.survey.HeightStore;
import java.util.List;
import java.util.UUID;

/** What happens to one chunk. Used by the populator and by deferred (main-thread) builds. */
public final class ChunkPopulation {
    private ChunkPopulation() {}

    /** Asks the main thread to survey a settlement's terrain. Must be thread-safe. */
    public interface SurveyRequests {
        void request(UUID world, Settlement s);
    }

    private static Palette.Climate climate(HeightStore store, Settlement s) {
        String c = store.climate(s.id());
        if (c == null) return null;
        try {
            return Palette.Climate.valueOf(c);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * @return true when the chunk is finished (its recorded points of interest in {@code ctx.rec}
     *     should be committed), false when it was deferred because its settlement hasn't been
     *     surveyed yet (it's then recorded as pending in the store)
     */
    public static boolean run(ChunkCtx ctx, SettlementPlanner planner, DungeonPlanner dungeons,
                              CountrysidePlanner countryside, HeightStore store, SurveyRequests surveys) {
        try {
            return runSteps(ctx, planner, dungeons, countryside, store, surveys);
        } finally {
            ctx.flushSpawns(); // after every step, so nothing is built over a spawned villager
        }
    }

    private static boolean runSteps(ChunkCtx ctx, SettlementPlanner planner, DungeonPlanner dungeons,
                              CountrysidePlanner countryside, HeightStore store, SurveyRequests surveys) {
        GenConfig cfg = ctx.cfg;
        int cx = ctx.cx, cz = ctx.cz;
        Settlement s = planner.settlementInRegion(Math.floorDiv(cx, cfg.regionSize), Math.floorDiv(cz, cfg.regionSize));
        boolean near = s != null && planner.near(s, cx, cz, cfg.blendChunks());
        boolean inside = s != null && planner.contains(s, cx, cz);
        int height = HeightStore.UNKNOWN;

        if (cfg.flatten && near) {
            height = store.height(s.id());
            if (height == HeightStore.UNKNOWN) {
                store.addPending(cx, cz);
                surveys.request(ctx.world.getUID(), s);
                return false;
            }
        }

        // Underground first, before any terrain reshaping above.
        boolean nearAnySettlement = s != null && planner.near(s, cx, cz, cfg.blendChunks() + 1);
        Volcano volcano = s == null ? planner.volcanoes().affecting(cx, cz) : null;
        WorldTree tree = s == null && volcano == null ? planner.worldTrees().affecting(cx, cz) : null;
        long t = Metrics.start();
        List<Dungeon> ds = dungeons.dungeonsTouchingChunk(cx, cz);
        for (Dungeon d : ds) DungeonRenderer.render(ctx, d, !nearAnySettlement && volcano == null && tree == null);
        if (!ds.isEmpty()) Metrics.stop(Phase.DUNGEONS, t);

        // A volcano owns its whole region: no settlement, roads or countryside there.
        if (volcano != null) {
            t = Metrics.start();
            VolcanoRenderer.render(ctx, volcano);
            Metrics.stop(Phase.VOLCANO, t);
            return true;
        }
        // So does a world tree.
        if (tree != null) {
            t = Metrics.start();
            WorldTreeRenderer.render(ctx, tree);
            Metrics.stop(Phase.WORLD_TREE, t);
            return true;
        }

        if (cfg.flatten && near) {
            if (height == HeightStore.CANCELLED) {
                inside = false;
                near = false;
            } else {
                t = Metrics.start();
                SettlementField field = planner.field(s, height, store.grid(s.id()));
                if (inside) {
                    Terraformer.flatten(ctx, field);
                    Metrics.stop(Phase.TERRAFORM, t);
                    t = Metrics.start();
                    SettlementRenderer.render(ctx, s, planner, field, climate(store, s), store.water(s.id()));
                    Metrics.stop(Phase.SETTLEMENT_RENDER, t);
                    return true;
                }
                Terraformer.blend(ctx, s, planner, field);
                Metrics.stop(Phase.TERRAFORM, t);
            }
        } else if (inside) {
            t = Metrics.start();
            SettlementRenderer.render(ctx, s, planner, null, null);
            Metrics.stop(Phase.SETTLEMENT_RENDER, t);
            return true;
        }

        t = Metrics.start();
        RoadMask mask = new RoadMask();
        List<Road> roads = planner.roadsNear(cx, cz);
        if (cfg.flatten && !roads.isEmpty()) {
            // Drop roads leading to settlements that were skipped (mostly water / too hilly).
            roads = roads.stream()
                    .filter(r -> store.height(r.fromId()) != HeightStore.CANCELLED
                            && store.height(r.toId()) != HeightStore.CANCELLED)
                    .toList();
        }
        if (!roads.isEmpty()) {
            mask.roads(roads, cfg.roadWidth, ctx.baseX, ctx.baseZ);
            boolean overgrown = roads.stream().anyMatch(Road::overgrown);
            RoadRenderer.render(ctx, mask, RoadRenderer.Surface.ROAD, overgrown ? 0.6 : 1.0, false, null, !near);
        }
        Metrics.stop(Phase.ROADS, t);
        if (!near) {
            t = Metrics.start();
            for (CountrysidePlanner.Site site : countryside.sitesInChunk(cx, cz)) CountrysideRenderer.render(ctx, site, mask);
            CountrysidePlanner.FieldRef field = countryside.fieldAt(cx, cz);
            if (field != null) CountrysideRenderer.renderField(ctx, field, mask);
            Metrics.stop(Phase.COUNTRYSIDE, t);
        } else {
            // Too close to a settlement's reshaped ground to build: the site won't exist.
            for (CountrysidePlanner.Site site : countryside.sitesInChunk(cx, cz)) ctx.rec.siteFailed(site.id());
        }
        return true;
    }
}
