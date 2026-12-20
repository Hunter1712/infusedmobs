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
     * included.
     */
    public static List<Vec3> candidates(Vec3 origin) {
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
     * pass. The pure selection seam behind every live search, so tests can
     * pin the policy with a fake predicate and no Level.
     */
    public static Optional<Vec3> firstAcceptable(List<Vec3> candidates, Predicate<Vec3> acceptable) {
        for (Vec3 candidate : candidates) {
            if (acceptable.test(candidate)) return Optional.of(candidate);
        }
        return Optional.empty();
    }

    /**
     * Finds a free spot near the origin, skipping spots already taken by a
     * sibling copy. Never returns the origin itself: the caller owns the
     * fallback (Rupture uses the corpse's own position).
     * <p>
     * On success the entity already stands at the returned spot — this
     * module owns the final position (the probe moves the entity because
     * the collision API reads its box). On empty the entity is left at the
     * last probe; the caller's fallback sets its position explicitly.
     */
    public static Optional<Vec3> findNearby(ServerLevel level, Entity entity, Vec3 origin,
                                            boolean requireFooting, Set<Vec3> taken) {
        return placeAt(entity, firstAcceptable(candidates(origin),
                placementTest(level, entity, requireFooting, taken)));
    }

    /**
     * Like {@link #findNearby} but never empty: when no candidate passes,
     * the entity is placed at the origin explicitly and the origin is
     * returned. Rupture uses this so the corpse-position fallback is this
     * module's decision, not the caller's — the entity always ends where
     * this module chose.
     */
    public static Vec3 findNearbyOrOrigin(ServerLevel level, Entity entity, Vec3 origin,
                                          boolean requireFooting, Set<Vec3> taken) {
        return findNearby(level, entity, origin, requireFooting, taken)
                .orElseGet(() -> {
                    entity.setPos(origin);
                    return origin;
                });
    }

    /** Moves the entity onto an accepted spot (the probe already left it at the last tested candidate). */
    private static Optional<Vec3> placeAt(Entity entity, Optional<Vec3> spot) {
        spot.ifPresent(entity::setPos);
        return spot;
    }

    /**
     * Finds a free spot at the origin or near it. Summon uses this so an
     * already-safe target is kept exactly and only an unsafe one is nudged.
     * On success the entity already stands at the returned spot.
     */
    public static Optional<Vec3> findHereOrNearby(ServerLevel level, Entity entity, Vec3 origin,
                                                  boolean requireFooting, Set<Vec3> taken) {
        List<Vec3> nearby = candidates(origin);
        List<Vec3> positions = new ArrayList<>(nearby.size() + 1);
        positions.add(origin);
        positions.addAll(nearby);
        return placeAt(entity, firstAcceptable(positions,
                placementTest(level, entity, requireFooting, taken)));
    }

    /**
     * The live placement test: not taken, body fits, footing when the caller
     * requires it, and no immediate-hazard block. The test moves the entity
     * to each candidate because the collision API reads its box; the find
     * methods move it onto the accepted spot before returning.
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
