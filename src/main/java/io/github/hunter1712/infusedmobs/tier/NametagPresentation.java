package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.ability.Ability;
import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.config.ModConfig;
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
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Nametag presentation behind the Infusion seam (spec 034): the one owner
 * of "present this Infused Mob's nametag" — gate fact (from
 * {@link InfusionGate}, never re-derived here), ability resolution, text,
 * mode application, writing/clearing, and the generated-tag bookkeeping
 * lifecycle.
 * <p>
 * The roll coordinator ({@link MobTierManager}) owns roll state and hands
 * mobs here; it composes none of the presentation story. Dependencies
 * point one way: the tracked snapshot and mob lookup are bound once at
 * mod init ({@link #bind}), never called back per refresh. The client
 * hover pick ({@link #pickHovered}) keeps its five adapters behind this
 * module's internal seam. Text/mode policy stays pure so it is
 * unit-tested without bootstrap.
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

    /** Tracked-roll source for {@link #refresh}, bound once at mod init (null until bound). */
    private static Supplier<Map<UUID, Rolled>> trackedSupplier;

    /** Mob lookup for {@link #refresh}, bound once at mod init (null until bound). */
    private static BiFunction<MinecraftServer, UUID, Mob> mobFinder;

    /**
     * Wires the roll-state source into this module at mod init — the one
     * direction of dependency. Refresh never calls back into the roll
     * coordinator per call; it reads through this binding. Refreshing
     * before binding is a wiring bug and fails fast rather than silently
     * presenting nothing.
     */
    public static void bind(Supplier<Map<UUID, Rolled>> tracked, BiFunction<MinecraftServer, UUID, Mob> finder) {
        trackedSupplier = java.util.Objects.requireNonNull(tracked, "tracked");
        mobFinder = java.util.Objects.requireNonNull(finder, "finder");
    }

    /**
     * Presents one mob's roll: gate fact in (from {@link InfusionGate}),
     * ability resolution, text, mode application, write or clear. While
     * gated — or for a non-powered roll — nothing is written and existing
     * mod-written names are left in place (never stripped). Registration
     * and refresh both cross only this method.
     */
    public static void present(Mob mob, Rolled rolled) {
        if (!InfusionGate.isActive(mob)) return;
        if (rolled == null || !rolled.isPowered()) return;
        setNametag(mob, textFor(mob, rolled), ModConfig.get().effectiveNametagMode());
    }

    /**
     * True when a name carries this mod's tier colour prefix — the mark the
     * client hover pick uses to tell mod-written tags from other hidden
     * names. Colour codes come from the Tier enum, so they cannot drift.
     */
    public static boolean isModTag(String name) {
        if (name == null) return false;
        for (MobTier tier : MobTier.values()) {
            if (name.startsWith(tier.colourCode())) return true;
        }
        return false;
    }

    /** Composed tag text for one mob's roll. */
    private static String textFor(Mob mob, Rolled rolled) {
        List<String> names = AbilityRegistry.getAbilitiesByIds(rolled.abilityIds()).stream()
                .map(Ability::name).toList();
        return text(rolled, names, mob.getType().getDescription().getString());
    }

    /** Roll -> coloured nametag text. Pure; no mob or level required. */
    static String text(Rolled rolled, List<String> abilityNames, String entityName) {
        MobTier tier = Rolled.tierOf(rolled);
        String colour = tier != null ? tier.colourCode() : "§7";
        if (abilityNames.isEmpty()) return colour + entityName;
        return colour + String.join("§7, ", abilityNames) + " §f" + entityName;
    }

    /**
     * True when the mod tag may replace the current name: there is no name,
     * the current name is the tag now being written, or it is the tag this
     * mod wrote earlier ({@code lastGeneratedText}). A player-given name is
     * never overwritten.
     */
    static boolean shouldOverwrite(String currentName, String generatedText, String lastGeneratedText) {
        return currentName == null
                || currentName.equals(generatedText)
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
    private static void setNametag(Mob mob, String text, NametagMode mode) {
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
     * Bookkeeping lifecycle, owned here: forgets the generated-tag record
     * when a removal clears live tracking (unload, death, despawn); a
     * dimension change keeps live state, so its record stays. On restore,
     * an unchanged tag still matches the recomputed text through
     * {@link #shouldOverwrite}. Callers state the fact; this module decides.
     */
    static void forgetIfLiveRemoved(UUID id, boolean liveCleared) {
        if (liveCleared) {
            LAST_GENERATED.remove(id);
        }
    }

    /** Clears every generated-tag record on server stop (and test isolation). */
    static void onServerStop() {
        LAST_GENERATED.clear();
    }

    /**
     * Re-presents every tracked mob under the current mode — the one
     * refresh pathway the gate seam calls on ungating. Shares
     * {@link #present}'s write path ({@link #setNametag}) but gates once per
     * level for the whole pass, so thousands of tracked mobs do not each
     * recompute blacklist + gamerule. Gated mobs write nothing and strip
     * nothing.
     */
    public static void refresh(MinecraftServer server) {
        if (trackedSupplier == null || mobFinder == null) {
            throw new IllegalStateException("NametagPresentation.refresh before bind(...) at mod init");
        }
        Map<net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level>, Boolean> gateByLevel =
                new HashMap<>();
        for (Map.Entry<UUID, Rolled> entry : trackedSupplier.get().entrySet()) {
            Mob mob = mobFinder.apply(server, entry.getKey());
            if (mob == null) continue;
            boolean active = gateByLevel.computeIfAbsent(mob.level().dimension(),
                    dim -> InfusionGate.isActive(mob));
            if (!active) continue;
            if (entry.getValue() == null || !entry.getValue().isPowered()) continue;
            setNametag(mob, textFor(mob, entry.getValue()), ModConfig.get().effectiveNametagMode());
        }
    }
}
