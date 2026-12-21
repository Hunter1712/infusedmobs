package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.ability.Ability;
import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.config.NametagMode;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * Nametag presentation behind the Infusion seam: roll -> coloured text,
 * visibility, and the tracked-mob refresh scan.
 * <p>
 * The roll coordinator ({@link MobTierManager}) owns state; this module owns
 * how a roll is shown. Text formatting is pure (no mob, no level) so it is
 * unit-tested without bootstrap; only the refresh boundary scans server
 * levels and writes nametags.
 */
public final class NametagPresentation {

    /**
     * Last tag text this mod wrote per mob UUID. A mob's roll can change
     * (Bequest conversion) while its old tag is still on it; the stale tag
     * is recognised through this record instead of equality with the new
     * text. Bounded to live-tracked mobs: unload and terminal removal
     * forget the record.
     */
    private static final Map<UUID, String> LAST_GENERATED = new HashMap<>();

    private NametagPresentation() {}

    /** Roll -> coloured nametag text. Pure; no mob or level required. */
    static String text(Rolled rolled, List<String> abilityNames, String entityName) {
        String colour = switch (rolled) {
            case Rolled.Tiered tiered -> tiered.tier().colourCode();
            case Rolled.Split split -> split.tier().colourCode();
            default -> "§7";
        };
        if (abilityNames.isEmpty()) return colour + entityName;
        return colour + String.join("§7, ", abilityNames) + " §f" + entityName;
    }

    /** Base entity-type name for nametags. */
    static String entityTypeName(Mob mob) {
        return mob.getType().getDescription().getString();
    }

    /** Ability display names in input order. */
    static List<String> abilityNames(List<Ability> abilities) {
        return abilities.stream().map(Ability::name).toList();
    }

    /**
     * True when a powered roll may be presented: gate active and roll is
     * Tiered or Split. While gated nothing is written and existing
     * mod-written names are left in place (never stripped).
     */
    static boolean shouldPresent(boolean gateActive, Rolled rolled) {
        return gateActive && (rolled instanceof Rolled.Tiered || rolled instanceof Rolled.Split);
    }

    /** True when the current name is the mod-generated tag, not a player name. */
    static boolean shouldClear(String currentName, String generatedText) {
        return currentName != null && currentName.equals(generatedText);
    }

    /**
     * True when the mod tag may replace the current name: there is no name,
     * the current name is the tag now being written, or it is the tag this
     * mod wrote earlier ({@code lastGeneratedText}). A player-given name is
     * never overwritten.
     */
    static boolean shouldOverwrite(String currentName, String generatedText, String lastGeneratedText) {
        return currentName == null
                || shouldClear(currentName, generatedText)
                || currentName.equals(lastGeneratedText);
    }

    /** What a write under a mode does to a mob's current custom name. */
    enum NametagAction { WRITE_VISIBLE, WRITE_HIDDEN, CLEAR, KEEP }

    /**
     * The mode matrix, pure: a player-given name is kept in every mode; with
     * no name or a mod-generated one (current or stale), {@code on} writes
     * visible, {@code hover} writes hidden and {@code off} clears.
     */
    static NametagAction actionFor(NametagMode mode, String currentName,
                                   String generatedText, String lastGeneratedText) {
        if (currentName != null
                && !shouldOverwrite(currentName, generatedText, lastGeneratedText)) {
            return NametagAction.KEEP;
        }
        if (mode == NametagMode.OFF) {
            return currentName == null ? NametagAction.KEEP : NametagAction.CLEAR;
        }
        return mode == NametagMode.ON
                ? NametagAction.WRITE_VISIBLE : NametagAction.WRITE_HIDDEN;
    }

    /**
     * Nearest candidate whose hitbox the eye ray reaches first: within
     * {@code maxDistance}, strictly before {@code blockDistance} (the first
     * solid block on the ray, or infinity when none stops it). An eye inside
     * a hitbox counts as distance 0. Pure segment-vs-box slab test shared by
     * every version's client shim; ties keep the first candidate.
     */
    public static <T> T pickHovered(Vec3 eye, Vec3 direction, double maxDistance,
                                    double blockDistance, List<T> candidates,
                                    Function<T, AABB> hitbox) {
        double lengthSq = direction.x * direction.x + direction.y * direction.y
                + direction.z * direction.z;
        if (lengthSq == 0 || candidates.isEmpty()) return null;
        double length = Math.sqrt(lengthSq);
        double[] origin = {eye.x, eye.y, eye.z};
        double[] step = {direction.x / length, direction.y / length, direction.z / length};
        T best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (T candidate : candidates) {
            AABB box = hitbox.apply(candidate);
            double[] min = {box.minX, box.minY, box.minZ};
            double[] max = {box.maxX, box.maxY, box.maxZ};
            double enter = Double.NEGATIVE_INFINITY;
            double exit = Double.POSITIVE_INFINITY;
            boolean missed = false;
            for (int axis = 0; axis < 3 && !missed; axis++) {
                if (Math.abs(step[axis]) < 1e-9) {
                    missed = origin[axis] < min[axis] || origin[axis] > max[axis];
                } else {
                    double t1 = (min[axis] - origin[axis]) / step[axis];
                    double t2 = (max[axis] - origin[axis]) / step[axis];
                    enter = Math.max(enter, Math.min(t1, t2));
                    exit = Math.min(exit, Math.max(t1, t2));
                }
            }
            if (missed || exit < enter || exit < 0) continue;
            double distance = Math.max(enter, 0);
            if (distance <= maxDistance && distance < blockDistance
                    && distance < bestDistance) {
                best = candidate;
                bestDistance = distance;
            }
        }
        return best;
    }

    /** Writes (or clears) a mob's custom nametag per the nametag mode. */
    static void setNametag(Mob mob, String text, NametagMode mode) {
        Component current = mob.getCustomName();
        String currentName = current == null ? null : current.getString();
        UUID id = mob.getUUID();
        NametagAction action = actionFor(mode, currentName, text, LAST_GENERATED.get(id));
        switch (action) {
            case CLEAR -> {
                mob.setCustomName(null);
                mob.setCustomNameVisible(false);
                LAST_GENERATED.remove(id);
            }
            case KEEP -> {
                if (currentName != null) LAST_GENERATED.remove(id);
            }
            case WRITE_VISIBLE, WRITE_HIDDEN -> {
                mob.setCustomName(Component.literal(text));
                mob.setCustomNameVisible(action == NametagAction.WRITE_VISIBLE);
                LAST_GENERATED.put(id, text);
            }
        }
    }

    /**
     * Drops the generated-tag record when the mob leaves live tracking
     * (unload, death, despawn). On restore, an unchanged tag still matches
     * the recomputed text through {@link #shouldClear}.
     */
    static void forget(UUID id) {
        LAST_GENERATED.remove(id);
    }

    /** Clears every generated-tag record (server stop and test isolation). */
    static void clearRecords() {
        LAST_GENERATED.clear();
    }

    /**
     * Applies or removes nametags for all tracked mobs based on the current
     * visibility setting. Called when the toggle changes via command.
     * <p>
     * The server-level scan lives here, not in the roll coordinator: the
     * coordinator hands over its tracked snapshot and this module finds each
     * mob and applies (or clears) its nametag.
     */
    public static void refresh(MinecraftServer server, NametagMode mode) {
        Map<UUID, Rolled> tracked = MobTierManager.trackedSnapshot();
        for (Map.Entry<UUID, Rolled> entry : tracked.entrySet()) {
            Mob mob = MobTierManager.findMob(server, entry.getKey());
            if (mob == null) continue;
            Rolled rolled = entry.getValue();
            if (!shouldPresent(InfusionGate.isActive(mob), rolled)) {
                continue;  // Gated or nothing — write nothing, strip nothing.
            }
            List<Ability> abilities = AbilityRegistry.getAbilitiesByIds(rolled.abilityIds());
            String text = text(rolled, abilityNames(abilities), entityTypeName(mob));
            setNametag(mob, text, mode);
        }
    }
}
