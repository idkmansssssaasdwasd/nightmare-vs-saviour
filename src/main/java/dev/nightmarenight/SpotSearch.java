package dev.nightmarenight;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Incremental (a few candidates per tick) search for safe spawn points:
 * one "base" for saviours/allies and N scattered points for nightmares.
 * Prefers taiga/spruce biomes in chunks nobody has spent time in (a cheap "naturally generated" heuristic).
 */
public final class SpotSearch {
    private static final int PER_TICK = 3;
    private static final Set<Block> HAZARDS = Set.of(Blocks.LAVA, Blocks.FIRE, Blocks.SOUL_FIRE, Blocks.CACTUS,
            Blocks.MAGMA_BLOCK, Blocks.POWDER_SNOW, Blocks.SWEET_BERRY_BUSH, Blocks.CAMPFIRE, Blocks.SOUL_CAMPFIRE,
            Blocks.WITHER_ROSE, Blocks.COBWEB);

    private final ServerLevel level;
    private final NNConfig cfg;
    private final BlockPos center;
    private final int needFar;
    private final Predicate<ServerPlayer> isParticipant;
    private final RandomSource rnd;

    public BlockPos base;
    public final List<BlockPos> far = new ArrayList<>();
    private int attempts;
    public boolean failed;

    public SpotSearch(ServerLevel level, NNConfig cfg, BlockPos center, int needFar, Predicate<ServerPlayer> isParticipant) {
        this.level = level; this.cfg = cfg; this.center = center; this.needFar = needFar;
        this.isParticipant = isParticipant; this.rnd = level.getRandom();
    }

    public boolean done() { return failed || (base != null && far.size() >= needFar); }

    public void tick() {
        for (int i = 0; i < PER_TICK && !done(); i++) step();
    }

    private void step() {
        attempts++;
        if (attempts > cfg.maxSearchAttempts * 2) { failed = true; return; }
        boolean requireTaiga = cfg.preferTaiga && attempts < cfg.maxSearchAttempts;

        if (base == null) {
            BlockPos c = ring(center, 120, cfg.searchRadius);
            BlockPos ok = validate(c, requireTaiga, true);
            if (ok != null) base = ok;
            return;
        }
        BlockPos c = ring(base, 48, 150);
        BlockPos ok = validate(c, requireTaiga && attempts < cfg.maxSearchAttempts * 1.5, true);
        if (ok == null) return;
        if (ok.distSqr(base) < sq(cfg.minSpacing)) return;
        for (BlockPos f : far) if (ok.distSqr(f) < sq(cfg.minSpacing)) return;
        far.add(ok);
    }

    private static double sq(double v) { return v * v; }

    private BlockPos ring(BlockPos o, int min, int max) {
        double ang = rnd.nextDouble() * Math.PI * 2;
        double d = min + rnd.nextDouble() * (max - min);
        return new BlockPos(o.getX() + (int) (Math.cos(ang) * d), 0, o.getZ() + (int) (Math.sin(ang) * d));
    }

    /** Returns the standing position (feet) or null if the column is unsuitable. */
    public BlockPos validate(BlockPos column, boolean requireTaiga, boolean checkCrowd) {
        int x = column.getX(), z = column.getZ();
        if (!level.getWorldBorder().isWithinBounds(new BlockPos(x, 64, z))) return null;

        var chunk = level.getChunk(x >> 4, z >> 4); // may generate the chunk
        if (chunk.getInhabitedTime() > cfg.maxInhabitedTicks) return null;

        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos feet = new BlockPos(x, y, z);
        if (y <= level.getMinY() + 2) return null;

        if (requireTaiga && !level.getBiome(feet).is(BiomeTags.IS_TAIGA)) return null;
        if (!isSafeStanding(level, feet)) return null;
        if (checkCrowd && crowded(feet)) return null;
        return feet;
    }

    /** Solid dry ground below, two free blocks, no hazards or leaves/ice nearby. Static: also used for return trips. */
    public static boolean isSafeStanding(ServerLevel level, BlockPos feet) {
        BlockPos ground = feet.below();
        BlockState g = level.getBlockState(ground);
        if (!g.isFaceSturdy(level, ground, net.minecraft.core.Direction.UP)) return false;
        if (!g.getFluidState().isEmpty() || g.is(BlockTags.LEAVES) || g.is(BlockTags.ICE)) return false;
        for (int dy = 0; dy <= 1; dy++) {
            BlockPos p = feet.above(dy);
            BlockState s = level.getBlockState(p);
            if (!s.getCollisionShape(level, p).isEmpty() || !s.getFluidState().isEmpty()) return false;
        }
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = -2; dy <= 1; dy++) {
            if (HAZARDS.contains(level.getBlockState(feet.offset(dx, dy, dz)).getBlock())) return false;
        }
        return true;
    }

    /** Called by the manager after validate(): rejects spots near too many non-participating players. */
    public boolean crowded(BlockPos p) {
        int r = cfg.nearbyPlayerRadius;
        long n = level.players().stream()
                .filter(pl -> !isParticipant.test(pl))
                .filter(pl -> pl.blockPosition().distSqr(p) < (double) r * r).count();
        return n > cfg.maxNearbyPlayers;
    }

    /** Nearby standing spot around a point (for clustering saviours). Falls back to the point itself. */
    public BlockPos scatterNear(BlockPos o, int radius) {
        for (int i = 0; i < 20; i++) {
            int x = o.getX() + rnd.nextInt(radius * 2 + 1) - radius;
            int z = o.getZ() + rnd.nextInt(radius * 2 + 1) - radius;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos f = new BlockPos(x, y, z);
            if (isSafeStanding(level, f)) return f;
        }
        return o;
    }
}
