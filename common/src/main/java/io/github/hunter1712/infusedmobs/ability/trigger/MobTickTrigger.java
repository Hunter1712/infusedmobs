package io.github.hunter1712.infusedmobs.ability.trigger;

import io.github.hunter1712.infusedmobs.ability.Ability;
import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.ability.TriggerType;
import io.github.hunter1712.infusedmobs.config.ModConfig;
import io.github.hunter1712.infusedmobs.platform.Platform;
import io.github.hunter1712.infusedmobs.tier.InfusionGate;
import io.github.hunter1712.infusedmobs.tier.MobTierManager;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Mob;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Handles the {@link TriggerType#TICK} trigger.
 * <p>
 * Every second, looks up each tick-capable mob by UUID across server levels
 * and applies its TICK abilities (Resistance, Strength, Speed, Regen).
 * Production callers cross one seam — {@link #tickServer(MinecraftServer)} —
 * which owns the UUID scan, mob lookup, ability filter and fire steps; the
 * internal loop ({@link #tickOnce}) is exercised with fakes.
 */
public final class MobTickTrigger {

    private static int tickCounter = 0;

    private MobTickTrigger() {}

    /** Resets the per-second schedule counter. Test-only — live code advances it in {@link #register}. */
    public static void resetForTests() {
        tickCounter = 0;
    }

    public static void register() {
        Platform.hooks().registerTickTrigger(server -> {
            // Shared-clock interval is a config number, read per tick so a
            // reload retunes the cadence without a restart (default 20 = 1s).
            tickCounter = advance(tickCounter, ModConfig.get().tickIntervalTicks());
            if (!shouldFire(tickCounter)) return;

            tickServer(server);
        });
    }

    /**
     * Pure counter step behind {@link #register}: advances the shared-clock
     * schedule without touching the event bus, so tests pin the cadence.
     */
    static int advance(int counter, int interval) {
        return (counter + 1) % interval;
    }

    /** Pure fire decision: the pass runs when the counter wraps to zero. */
    static boolean shouldFire(int counter) {
        return counter == 0;
    }

    /**
     * Runs one per-second TICK pass. The only production entry: the scan,
     * lookup, ability filter and fire facts are composed here, not by callers.
     */
    public static void tickServer(MinecraftServer server) {
        tickOnce(
                MobTierManager.tickCapableMobUUIDs(),
                uuid -> MobTierManager.findMob(server, uuid),
                // Fire-time gate, shared with the other triggers.
                InfusionGate::isActive,
                mob -> MobTierManager.getAbilitiesByTrigger(mob, TriggerType.TICK),
                (abilities, mob) -> AbilityRegistry.fireForTrigger(abilities, TriggerType.TICK, mob, null, 0f));
    }

    /**
     * Internal seam behind {@link #tickServer}: resolves each id to a mob,
     * skips missing mobs, gated mobs, and mobs with no TICK abilities, and
     * fires the rest. Generic over the mob holder so unit tests pin the
     * dispatch with fakes.
     *
     * @return the number of mobs actually fired
     */
    static <M> int tickOnce(Set<UUID> ids, Function<UUID, M> finder,
                            Predicate<M> gateActive,
                            Function<M, List<Ability>> abilitiesFor,
                            BiConsumer<List<Ability>, M> fire) {
        int fired = 0;
        for (UUID uuid : ids) {
            M mob = finder.apply(uuid);
            if (mob == null || !gateActive.test(mob)) continue;
            List<Ability> abilities = abilitiesFor.apply(mob);
            if (abilities == null || abilities.isEmpty()) continue;
            fire.accept(abilities, mob);
            fired++;
        }
        return fired;
    }
}
