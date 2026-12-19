package io.github.hunter1712.infusedmobs.tier;

import io.github.hunter1712.infusedmobs.config.ModConfig;
import io.github.hunter1712.infusedmobs.gamerules.ModGameRules;
import io.github.hunter1712.infusedmobs.platform.Platform;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

import java.util.Optional;

/**
 * Decides whether infusion is active in a level.
 * <p>
 * The Gamerule Gate ({@code infusedmobs:enabled}, per-save) is combined per
 * dimension with the World Blacklist (config): infusion runs only when the
 * dimension is not blacklisted and the gamerule is on — the blacklist
 * dominates.
 */
public final class InfusionGate {

    private InfusionGate() {}

    /**
     * Why the mod is (or isn't) active in a level — used by summon to give
     * precise feedback and by assignment to gate infusion.
     */
    public enum Status {
        /** Mod active: not blacklisted and the {@code infusedmobs:enabled} rule is on. */
        ACTIVE,
        /** The level's dimension is on the config blacklist. */
        WORLD_BLACKLISTED,
        /** The {@code infusedmobs:enabled} gamerule is off. */
        RULE_DISABLED
    }

    /** Status of the mod in the given level. */
    public static Status status(ServerLevel level) {
        boolean blacklisted = ModConfig.get().isWorldBlacklisted(Platform.hooks().dimensionId(level));
        // The Shim already resolves a missing rule to its default; the gate
        // decides on that resolved value, never resolves a second time.
        return status(blacklisted, ModGameRules.isEnabled(level.getServer()));
    }

    /**
     * True when infusion may fire for this entity right now — the one
     * fire-time gate check every trigger shares (hurt, tick, death), so a
     * runtime gamerule/blacklist change stops already-loaded mobs alike.
     */
    public static boolean isActive(LivingEntity entity) {
        return entity.level() instanceof ServerLevel level && status(level) == Status.ACTIVE;
    }

    /** Pure decision helper — unit-testable without Minecraft bootstrap. */
    static Status status(boolean worldBlacklisted, boolean enabled) {
        if (worldBlacklisted) return Status.WORLD_BLACKLISTED;
        return enabled ? Status.ACTIVE : Status.RULE_DISABLED;
    }

    /**
     * Summon refusal text for the given status, or empty when active.
     * Behind the Gating seam so the summon command never branches on
     * statuses itself — one place owns both the decision and its wording.
     *
     * @param status the gate decision for the target level
     * @param dimensionId string form of the target dimension, named in the
     *                    blacklist fix hint
     * @return refusal text, or empty when {@code status} is active
     */
    public static Optional<String> refusalMessage(Status status, String dimensionId) {
        return switch (status) {
            case ACTIVE -> Optional.empty();
            case WORLD_BLACKLISTED -> Optional.of("§cThis world is on the infused-mobs blacklist. "
                    + "Remove it with §f/infusedmobs world remove "
                    + dimensionId + "§c to summon here.");
            case RULE_DISABLED -> Optional.of("§cInfused mobs are disabled in this world. "
                    + "Enable them with §f/gamerule infusedmobs:enabled true§c.");
        };
    }
}
