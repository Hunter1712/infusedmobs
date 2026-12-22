package io.github.hunter1712.infusedmobs.gamerules;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleFactory;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleRegistry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameRules;

import java.lang.ref.WeakReference;
import java.util.function.Consumer;

/**
 * Custom gamerules for Infused Mobs, registered via Fabric's
 * {@link GameRuleRegistry} during mod initialisation.
 * <p>
 * Gamerules give per-world-save control that survives restarts and can be
 * set at launch by modpack makers (datapacks, gamerule-modifying mods, or
 * the in-game {@code /gamerule} command):
 * <ul>
 *   <li>{@code infusedmobs:enabled} — master switch for the mod in a world.
 *       When {@code false}, mobs spawn as vanilla (no tiers, abilities,
 *       nametags) and summoning is refused.</li>
 * </ul>
 * The rule is combined with the config blacklist by
 * {@link io.github.hunter1712.infusedmobs.tier.InfusionGate#status}.
 */
public final class ModGameRules {

    /** Master switch — set false to disable the mod in this world save. */
    public static final GameRules.Key<GameRules.BooleanValue> ENABLED =
            GameRuleRegistry.register("infusedmobs:enabled", GameRules.Category.MOBS,
                    GameRuleFactory.createBooleanRule(true));

    private ModGameRules() {}

    /**
     * Registers the rule. Must be called from {@code onInitialize}.
     * (Fabric's registry handles actual registration at class-load;
     * this method exists for API parity with other versions.)
     */
    public static void register() {
        // No-op: ENABLED is registered via GameRuleRegistry at class init.
    }

    /** Version-agnostic check for the master switch. Resolves a missing rule to its default. */
    public static boolean isEnabled(MinecraftServer server) {
        try {
            return server.getGameRules().getBoolean(ENABLED);
        } catch (IllegalArgumentException absent) {
            // Rule not yet stored in this save (e.g. pre-registration or an
            // older save) — resolve to the registered default instead of throwing.
            return defaultValue();
        }
    }

    /**
     * Runs the callback when the master switch is turned on; polls because
     * this version has no game-rule event. The previous server is held
     * weakly: this callback is registered for the life of the process, so a
     * strong reference would pin an exited singleplayer world in memory.
     */
    public static void onEnabledTurnedOn(Consumer<MinecraftServer> callback) {
        class Previous {
            WeakReference<MinecraftServer> server;
            boolean enabled;
        }
        Previous previous = new Previous();
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            boolean enabled = isEnabled(server);
            MinecraftServer previousServer = previous.server == null ? null : previous.server.get();
            if (previousServer == server && enabled && !previous.enabled) {
                callback.accept(server);
            }
            previous.server = new WeakReference<>(server);
            previous.enabled = enabled;
        });
    }

    // ========================================
    // Pure resolution helper (unit-testable without Minecraft bootstrap)
    // ========================================

    /** Returns {@code stored} when set, otherwise {@code defaultValue}. */
    public static boolean resolveRule(Boolean stored, boolean defaultValue) {
        return stored != null ? stored : defaultValue;
    }

    /** Default value of the master switch (matches the registered rule). */
    public static boolean defaultValue() {
        return true;
    }
}
