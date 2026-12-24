package io.github.hunter1712.infusedmobs.placement;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Chooses where a mob enters the world when the intended spot may be blocked.
 * <p>
 * The candidate order is shared by both callers: the two diagonals Rupture
 * has always used come first, so the common case looks unchanged, then the
 * other two diagonals, then the four cardinals. Each ring is tried planar at
 * the origin's Y first, then one block up, then one block down.
 * <p>
 * Placement is a result, not an entity side effect (spec 031): {@link #place}
 * returns the chosen position or a named failure and states where the entity
 * stands in each case. Probing still moves the entity internally (the
 * collision API reads its box), but no caller outcome depends on probe side
 * effects — on success the entity stands at the returned spot, on failure it
 * is restored to the origin.
 */
public final class SafePlacement {

    /** Horizontal offsets (ring radius, not Euclidean), each tried with the eight directions below. */
    private static final double[] RINGS = {1.5, 2.5, 3.5, 4.5};

    /** Feet offsets per ring: planar first, then one block up, then one block down. */
    private static final double[] VERTICAL_OFFSETS = {0.0, 1.0, -1.0};

    /**
     * Eight directions per ring: the two current Rupture diagonals first,
     * then the other two diagonals, then the four cardinals.
     */
    private static final double[][] DIRECTIONS = {
            {-1.0, -1.0}, {1.0, 1.0}, {-1.0, 1.0}, {1.0, -1.0},
            {0.0, -1.0}, {0.0, 1.0}, {-1.0, 0.0}, {1.0, 0.0}
    };

    /** Shrink applied to the entity box so a block merely touched is not a hit. */
    private static final double BOX_EPSILON = 1.0E-7;

    /** Tiny drop below the feet used to find the support block. */
    private static final double SUPPORT_PROBE = 1.0E-3;

    private SafePlacement() {}

    /**
     * Ordered candidate positions around the origin: four rings, each planar
     * first, then one block up, then one block down. The origin itself is not
     * included. Internal seam: the candidate arithmetic cannot be reached
     * through {@link #place} without a live level, so this package's tests
     * pin it directly.
     */
    static List<Vec3> candidates(Vec3 origin) {
        List<Vec3> positions = new ArrayList<>(
                RINGS.length * VERTICAL_OFFSETS.length * DIRECTIONS.length);
        for (double ring : RINGS) {
            for (double dy : VERTICAL_OFFSETS) {
                for (double[] direction : DIRECTIONS) {
                    positions.add(new Vec3(
                            origin.x + direction[0] * ring,
                            origin.y + dy,
                            origin.z + direction[1] * ring));
                }
            }
        }
        return List.copyOf(positions);
    }

    /**
     * Returns the first candidate the predicate accepts, or empty when none
     * pass. Internal selection step behind {@link #place}.
     */
    static Optional<Vec3> firstAcceptable(List<Vec3> candidates, Predicate<Vec3> acceptable) {
        for (Vec3 candidate : candidates) {
            if (acceptable.test(candidate)) return Optional.of(candidate);
        }
        return Optional.empty();
    }

    /** How the origin itself participates in placement. */
    public enum OriginPolicy {
        /**
         * Try the origin first, then nearby candidates; no acceptable spot
         * fails. Summon-here: an already-safe target is kept exactly and
         * only an unsafe one is nudged.
         */
        HERE_OR_NEARBY,
        /**
         * Try nearby candidates only; when none pass, fall back to the
         * origin as a placed result. Split-nearby: Rupture copies fan out
         * around the corpse and stack at its position as last resort, so
         * placement never fails for a copy.
         */
        NEARBY_OR_ORIGIN
    }

    /**
     * The outcome of one placement: the position the entity now stands at,
     * or a named failure (the entity restored to the origin it was probed
     * from). Callers switch on this result — never on where probing left
     * the entity.
     */
    public sealed interface PlacementResult {
        /** Placed at {@code position} (the origin itself under a fallback policy). */
        record Placed(Vec3 position) implements PlacementResult {}

        /** No acceptable spot; the entity stands restored at {@code position} (the origin). */
        record Failed(Vec3 position) implements PlacementResult {}
    }

    /**
     * Places the entity at the first acceptable candidate under the given
     * origin policy, skipping spots already taken by a sibling copy. On
     * {@link PlacementResult.Placed} the entity stands at the returned
     * position; on {@link PlacementResult.Failed} it stands restored at
     * the origin. Under {@link OriginPolicy#NEARBY_OR_ORIGIN} the result is
     * always placed (the origin is the fallback), so a caller using that
     * policy never sees a failure outcome.
     */
    public static PlacementResult place(ServerLevel level, Entity entity, Vec3 origin,
                                        boolean requireFooting, Set<Vec3> taken,
                                        OriginPolicy policy) {
        List<Vec3> positions = candidates(origin);
        if (policy == OriginPolicy.HERE_OR_NEARBY) {
            List<Vec3> withOrigin = new ArrayList<>(positions.size() + 1);
            withOrigin.add(origin);
            withOrigin.addAll(positions);
            positions = withOrigin;
        }
        Optional<Vec3> spot = firstAcceptable(positions,
                placementTest(level, entity, requireFooting, taken));
        if (spot.isPresent()) {
            entity.setPos(spot.get());
            return new PlacementResult.Placed(spot.get());
        }
        entity.setPos(origin);
        return policy == OriginPolicy.NEARBY_OR_ORIGIN
                ? new PlacementResult.Placed(origin)
                : new PlacementResult.Failed(origin);
    }

    /**
     * The live placement test: not taken, body fits, footing when the caller
     * requires it, and no immediate-hazard block. The test moves the entity
     * to each candidate because the collision API reads its box; {@link #place}
     * moves it onto the accepted spot (or restores the origin) before returning.
     */
    private static Predicate<Vec3> placementTest(ServerLevel level, Entity entity,
                                                 boolean requireFooting, Set<Vec3> taken) {
        return candidate -> {
            if (taken.contains(candidate)) return false;
            entity.setPos(candidate);
            if (!level.noCollision(entity)) return false;
            if (requireFooting && !hasFooting(level, candidate)) return false;
            return !hazardous(level, entity, candidate);
        };
    }

    /** True when the block under the candidate's feet has a collision shape. */
    private static boolean hasFooting(ServerLevel level, Vec3 candidate) {
        BlockPos support = supportPos(candidate);
        return !level.getBlockState(support).getCollisionShape(level, support).isEmpty();
    }

    /**
     * True when the entity's body, or the block it would stand on, is a block
     * that damages on contact. The support block is checked for every caller:
     * "no footing" means the spot does not need ground, not that standing on
     * magma or a campfire is safe. Fire-family damage is waived by fire
     * immunity, powder snow by freeze immunity; cactus, sweet berries and
     * wither roses are never waived.
     */
    private static boolean hazardous(ServerLevel level, Entity entity, Vec3 candidate) {
        AABB box = entity.getBoundingBox().inflate(-BOX_EPSILON);
        for (BlockPos pos : BlockPos.betweenClosed(
                BlockPos.containing(box.minX, box.minY, box.minZ),
                BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            if (hazardous(level.getBlockState(pos), entity)) return true;
        }
        return hazardous(level.getBlockState(supportPos(candidate)), entity);
    }

    /** The block directly under the feet. */
    private static BlockPos supportPos(Vec3 candidate) {
        return BlockPos.containing(candidate.x, candidate.y - SUPPORT_PROBE, candidate.z);
    }

    /** Per-block hazard classification behind {@link #hazardous}. */
    private static boolean hazardous(BlockState state, Entity entity) {
        return hazardous(hazardKind(state.getBlock()), entity.canFreeze(), entity.fireImmune());
    }

    /** Contact-hazard kind of a block — plain data, no entity required. */
    enum ContactHazard {
        /** Damages on contact, never waived (cactus, sweet berries, wither roses). */
        ALWAYS,
        /** Hazardous only for entities that can freeze (powder snow). */
        POWDER_SNOW,
        /** Hazardous unless fire-immune (fire, lava, magma, campfires). */
        FIRE_FAMILY,
        /** Ordinary block. */
        NONE
    }

    /**
     * Pure hazard decision behind {@link #hazardous(BlockState, Entity)}:
     * kinds carry their waiver rule so tests pin the matrix on plain
     * booleans, with no Level or entity bootstrap.
     */
    static boolean hazardous(ContactHazard kind, boolean canFreeze, boolean fireImmune) {
        return switch (kind) {
            case ALWAYS -> true;
            case POWDER_SNOW -> canFreeze;
            case FIRE_FAMILY -> !fireImmune;
            case NONE -> false;
        };
    }

    /** Block -> hazard kind. The one place block identity is classified. */
    private static ContactHazard hazardKind(Block block) {
        if (block == Blocks.CACTUS || block == Blocks.SWEET_BERRY_BUSH
                || block == Blocks.WITHER_ROSE) {
            return ContactHazard.ALWAYS;
        }
        if (block == Blocks.POWDER_SNOW) {
            return ContactHazard.POWDER_SNOW;
        }
        if (block == Blocks.FIRE || block == Blocks.SOUL_FIRE || block == Blocks.LAVA
                || block == Blocks.MAGMA_BLOCK || block == Blocks.CAMPFIRE
                || block == Blocks.SOUL_CAMPFIRE) {
            return ContactHazard.FIRE_FAMILY;
        }
        return ContactHazard.NONE;
    }
}
