package io.github.willywonka125.SignolegisRPG.worldgen.gen;

import io.github.willywonka125.SignolegisRPG.worldgen.api.LootContext;
import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiKind;
import java.util.SplittableRandom;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.BlockState;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.loot.LootTable;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.EntityType;
import org.bukkit.loot.LootTables;
import org.bukkit.loot.Lootable;

/**
 * Writes blocks into the current chunk (chunk-local x/z, world y). Writes outside the chunk are
 * dropped so structures can never bleed into neighbours. When {@code integrity < 1} blocks are
 * randomly removed or weathered to make ruins.
 */
public final class Build {
    public final ChunkCtx ctx;
    public final SplittableRandom rnd;
    private final double integrity;
    /** Blocks at or below this Y never decay (floors/foundations). */
    private int decayBaseY = Integer.MIN_VALUE;

    /** Start a new structure: decay is measured from this floor height. */
    public void beginStructure(int floorY) {
        decayBaseY = floorY;
    }

    /**
     * Decay randomness is a pure function of world position, so a ruin straddling a chunk border
     * crumbles identically on both sides.
     */
    private double posRandom(int wx, int y, int wz, long salt) {
        return io.github.willywonka125.SignolegisRPG.worldgen.plan.Hash.unit(io.github.willywonka125.SignolegisRPG.worldgen.plan.Hash.of(ctx.seed ^ salt, wx, y, wz));
    }

    private static volatile boolean warnedEntity, warnedLoot, warnedSpawner, warnedSign;

    public Build(ChunkCtx ctx, double integrity, SplittableRandom rnd) {
        this.ctx = ctx;
        this.integrity = integrity;
        this.rnd = rnd;
    }

    public boolean ruined() {
        return integrity < 1;
    }

    public static boolean inChunk(int lx, int lz) {
        return lx >= 0 && lx < 16 && lz >= 0 && lz < 16;
    }

    private boolean inBounds(int lx, int y, int lz) {
        return inChunk(lx, lz) && y >= ctx.minY && y < ctx.maxY;
    }

    public void set(int lx, int y, int lz, BlockData d) {
        if (!inBounds(lx, y, lz)) return;
        if (integrity < 1) {
            d = decay(d, lx, y, lz);
            if (d == null) return;
        }
        ctx.region.setBlockData(ctx.baseX + lx, y, ctx.baseZ + lz, d);
    }

    public void set(int lx, int y, int lz, Material m) {
        set(lx, y, lz, Blocks.of(m));
    }

    /** Write without decay (terrain shaping, clearing). */
    public void setRaw(int lx, int y, int lz, BlockData d) {
        if (inBounds(lx, y, lz)) ctx.region.setBlockData(ctx.baseX + lx, y, ctx.baseZ + lz, d);
    }

    public void setRaw(int lx, int y, int lz, Material m) {
        setRaw(lx, y, lz, Blocks.of(m));
    }

    public Material type(int lx, int y, int lz) {
        if (!inBounds(lx, y, lz)) return Material.AIR;
        return ctx.region.getType(ctx.baseX + lx, y, ctx.baseZ + lz);
    }

    /**
     * Give the chest at this position a loot table. Chests in neighbouring chunks (part of a building
     * straddling the border) are still recorded, so the building's point of interest lists all of its
     * chests; their loot is set when that chunk generates.
     */
    public void loot(int lx, int y, int lz, LootTables table) {
        if (!ctx.cfg.loot || y < ctx.minY || y >= ctx.maxY) return;
        int wx = ctx.baseX + lx, wz = ctx.baseZ + lz;
        try {
            boolean here = inChunk(lx, lz);
            BlockState st = here ? ctx.region.getBlockState(wx, y, wz) : null;
            if (here && !(st instanceof Lootable)) return; // decayed away or not a container
            NamespacedKey key = table.getKey();
            LootTable lt = null;
            if (ctx.lootHook != null) {
                Recorder rec = ctx.rec;
                LootContext.Source src = rec.volcanoId != 0 ? LootContext.Source.VOLCANO
                        : rec.dungeonId != 0 ? LootContext.Source.DUNGEON
                        : rec.kind() == PoiKind.RUIN ? LootContext.Source.RUIN : LootContext.Source.SETTLEMENT;
                PoiKind kind = rec.volcanoId != 0 ? PoiKind.VOLCANO : rec.kind();
                NamespacedKey custom = ctx.lootHook.resolve(new LootContext(ctx.world.getUID(), ctx.world.getName(), src,
                        wx, y, wz, key, kind, rec.settlementType, rec.settlementId, rec.dungeonId,
                        rec.dungeonTier, rec.dungeonRoom));
                if (custom != null) {
                    lt = Bukkit.getLootTable(custom);
                    if (lt != null) key = custom;
                }
            }
            if (here) {
                if (lt == null) lt = table.getLootTable();
                Lootable l = (Lootable) st;
                l.setLootTable(lt);
                l.setSeed(rnd.nextLong());
                st.update(true, false);
            }
            ctx.rec.chest(wx, y, wz, key.toString());
        } catch (RuntimeException e) {
            if (!warnedLoot) {
                warnedLoot = true;
                ctx.log.log(Level.WARNING, "Could not set chest loot during generation (further errors hidden)", e);
            }
        }
    }

    /** Monster spawner for the given entity type name (e.g. "skeleton"). */
    public void spawner(int lx, int y, int lz, String mob) {
        if (!inBounds(lx, y, lz)) return;
        setRaw(lx, y, lz, Material.SPAWNER);
        try {
            BlockState st = ctx.region.getBlockState(ctx.baseX + lx, y, ctx.baseZ + lz);
            if (st instanceof CreatureSpawner cs) {
                cs.setSpawnedType(EntityType.valueOf(mob.toUpperCase(java.util.Locale.ROOT)));
                st.update(true, false);
            }
        } catch (RuntimeException e) {
            if (!warnedSpawner) {
                warnedSpawner = true;
                ctx.log.log(Level.WARNING, "Could not configure spawner during generation (further errors hidden)", e);
            }
        }
    }

    /** Place a sign block and write its text on both sides (waxed, so players can't edit it). */
    public void sign(int lx, int y, int lz, BlockData d, String[] lines) {
        if (!inBounds(lx, y, lz)) return;
        if (integrity < 1) return; // nobody keeps the signs up in ruins
        setRaw(lx, y, lz, d);
        try {
            BlockState st = ctx.region.getBlockState(ctx.baseX + lx, y, ctx.baseZ + lz);
            if (st instanceof org.bukkit.block.Sign sign) {
                for (org.bukkit.block.sign.Side side : org.bukkit.block.sign.Side.values()) {
                    org.bukkit.block.sign.SignSide ss = sign.getSide(side);
                    for (int i = 0; i < Math.min(4, lines.length); i++) ss.setLine(i, lines[i]);
                }
                sign.setWaxed(true);
                st.update(true, false);
            }
        } catch (RuntimeException e) {
            if (!warnedSign) {
                warnedSign = true;
                ctx.log.log(Level.WARNING, "Could not write a sign during generation (further errors hidden)", e);
            }
        }
    }

    public void spawn(int lx, int y, int lz, EntityType type) {
        if (!inBounds(lx, y, lz)) return;
        try {
            Location loc = new Location(ctx.liveWorld, ctx.baseX + lx + 0.5, y, ctx.baseZ + lz + 0.5);
            ctx.region.spawnEntity(loc, type);
        } catch (RuntimeException e) {
            if (!warnedEntity) {
                warnedEntity = true;
                ctx.log.log(Level.WARNING, "Could not spawn " + type + " during generation (further errors hidden)", e);
            }
        }
    }

    /** A villager (adult or child) standing at this spot. */
    public void spawnVillager(int lx, int y, int lz, boolean child) {
        if (!inBounds(lx, y, lz)) return;
        try {
            Location loc = new Location(ctx.liveWorld, ctx.baseX + lx + 0.5, y, ctx.baseZ + lz + 0.5);
            org.bukkit.entity.Entity e = ctx.region.spawnEntity(loc, EntityType.VILLAGER);
            if (child && e instanceof org.bukkit.entity.Ageable a) a.setBaby();
        } catch (RuntimeException e) {
            if (!warnedEntity) {
                warnedEntity = true;
                ctx.log.log(Level.WARNING, "Could not spawn a villager during generation (further errors hidden)", e);
            }
        }
    }

    // ---------------------------------------------------------------- decay

    /**
     * Ruins crumble from the top: each column survives up to a random height, so walls end in
     * ragged tops instead of leaving floating blocks. Below that only fragile blocks and the odd
     * hole disappear.
     */
    private BlockData decay(BlockData d, int lx, int y, int lz) {
        Material m = d.getMaterial();
        if (m.isAir()) return d;
        int rel = y - decayBaseY;
        int wx = ctx.baseX + lx, wz = ctx.baseZ + lz;
        if (Blocks.isPerishable(m)) {
            // Ancient ruins: wood, cloth and glass are long gone; only stone, brick, metal and earth remain.
            if (m == Material.CHEST || m == Material.TRAPPED_CHEST || m == Material.BARREL) {
                // What was stored on the ground floor lies buried; brush it out (the loot table is kept).
                return rel <= 1 ? Blocks.of(sandy(wx, y, wz) ? Material.SUSPICIOUS_SAND : Material.SUSPICIOUS_GRAVEL) : null;
            }
            if (rel <= 0 && m.isOccluding()) {
                // Rotted floors and foundations leave earth behind, not holes.
                double r = posRandom(wx, y, wz, 0xD4L);
                return Blocks.of(r < 0.4 ? Material.COARSE_DIRT : r < 0.65 ? Material.ROOTED_DIRT
                        : r < 0.85 ? Material.DIRT : Material.MOSS_BLOCK);
            }
            return null;
        }
        if (rel > 0) {
            int surviveTo = (int) Math.round(integrity * 13 * Math.pow(posRandom(wx, decayBaseY, wz, 0xD1L), 0.6));
            if (rel > surviveTo) return null;
            double loss = Blocks.isFragile(m) ? 0.88 : (1 - integrity) * (Blocks.isWood(m) ? 0.3 : 0.12);
            if (posRandom(wx, y, wz, 0xD2L) < loss) return null;
        }
        return weather(d, posRandom(wx, y, wz, 0xD3L));
    }

    private boolean sandy(int wx, int y, int wz) {
        try {
            String b = ctx.region.getBiome(wx, y, wz).getKey().getKey();
            return b.contains("desert") || b.contains("badlands") || b.contains("beach");
        } catch (RuntimeException e) {
            return false;
        }
    }

    private BlockData weather(BlockData d, double r) {
        String s = d.getAsString();
        try {
            if (s.startsWith("minecraft:cobblestone") && r < 0.45) {
                return Bukkit.createBlockData("minecraft:mossy_" + s.substring("minecraft:".length()));
            }
            if (s.startsWith("minecraft:stone_brick")) {
                if (r < 0.3) return Bukkit.createBlockData("minecraft:mossy_" + s.substring("minecraft:".length()));
                if (r < 0.55 && s.equals("minecraft:stone_bricks")) return Blocks.of(Material.CRACKED_STONE_BRICKS);
            }
        } catch (IllegalArgumentException ignored) {
            // variant doesn't exist; keep original
        }
        return d;
    }
}
