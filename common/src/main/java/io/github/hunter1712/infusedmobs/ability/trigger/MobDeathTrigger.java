package io.github.hunter1712.infusedmobs.ability.trigger;

import io.github.hunter1712.infusedmobs.ability.AbilityRegistry;
import io.github.hunter1712.infusedmobs.ability.TriggerType;
import io.github.hunter1712.infusedmobs.platform.Platform;
import io.github.hunter1712.infusedmobs.tier.InfusionGate;
import io.github.hunter1712.infusedmobs.tier.MobTierManager;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/**
 * Handles the {@link TriggerType#DEATH} trigger.
 * <p>
 * Fires all DEATH abilities in the fixed priority order (Combust, then
 * Rupture, then Bequest) so copies and converts spawn after the parent's
 * blast, then cleans up tier tracking to prevent memory leaks.
 */
public final class MobDeathTrigger {

    private MobDeathTrigger() {}

    public static void register() {
        Platform.hooks().registerDeathTrigger(MobDeathTrigger::onDeath);
    }

    static void onDeath(LivingEntity entity, DamageSource source) {
        if (!(entity instanceof Mob mob)) return;

        LivingEntity killer = resolveKiller(source.getEntity());
        // The Gamerule Gate is owned here, where the level is known: DEATH
        // effects assume permission to act instead of re-checking it.
        boolean gateActive = InfusionGate.isActive(mob);

        dispatchDeath(gateActive,
                // Fire ALL DEATH abilities
                () -> AbilityRegistry.fireForTrigger(
                        MobTierManager.getAbilitiesByTrigger(mob, TriggerType.DEATH), TriggerType.DEATH,
                        mob, killer, 0f),
                // Clean up tracking — runs even when gated off
                () -> MobTierManager.removeMob(mob));
    }

    /**
     * Gate + fire + cleanup ordering behind {@link #onDeath}: DEATH
     * Abilities fire only when the Gamerule Gate is active, but tracking
     * cleanup runs either way — a gated-off death must not leak its roll.
     */
    static void dispatchDeath(boolean gateActive, Runnable fireDeath, Runnable cleanup) {
        if (gateActive) fireDeath.run();
        cleanup.run();
    }

    /**
     * Pure killer resolution behind {@link #onDeath}: the damage-source
     * owner passes through only when living, else null. Plain reference
     * logic so tests pin the mapping without a damage source.
     */
    static LivingEntity resolveKiller(Entity attacker) {
        return attacker instanceof LivingEntity living ? living : null;
    }
}
