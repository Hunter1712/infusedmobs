package io.github.hunter1712.infusedmobs.ability.trigger;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the HURT trigger's attacker-resolution truth table: direct melee and
 * mob-owned projectiles count as Infused Mob attacks; anything else does
 * not. Runs on the pure boolean seam — no entities, no bootstrap.
 */
class MobHurtTriggerTest {

    @Test
    void directMeleeCounts() {
        assertTrue(MobHurtTrigger.isMobAttack(true, false, false));
    }

    @Test
    void mobOwnedProjectileCounts() {
        assertTrue(MobHurtTrigger.isMobAttack(false, true, true));
    }

    @Test
    void nonMobOwnerDoesNotCount() {
        assertFalse(MobHurtTrigger.isMobAttack(false, true, false));
    }

    @Test
    void nullAttackerDoesNotCount() {
        assertFalse(MobHurtTrigger.isMobAttack(false, false, false));
    }

    @Test
    void nonMobNonProjectileDoesNotCount() {
        assertFalse(MobHurtTrigger.isMobAttack(false, false, true));
    }

    // ---- isPlayerAttack — the Thorns-side twin of the table above ----

    @Test
    void directPlayerMeleeCountsForThorns() {
        assertTrue(MobHurtTrigger.isPlayerAttack(true, false, false));
    }

    @Test
    void playerOwnedProjectileCountsForThorns() {
        assertTrue(MobHurtTrigger.isPlayerAttack(false, true, true));
    }

    @Test
    void mobOwnedProjectileDoesNotCountForThorns() {
        assertFalse(MobHurtTrigger.isPlayerAttack(false, true, false));
    }

    @Test
    void nullAttackerDoesNotCountForThorns() {
        assertFalse(MobHurtTrigger.isPlayerAttack(false, false, false));
    }

    // ---- dispatch — the fire-time gate both HURT directions cross ----

    @Test
    void gatedDispatchFiresNothing() {
        AtomicBoolean ran = new AtomicBoolean(false);

        MobHurtTrigger.dispatch(false, () -> ran.set(true));

        assertFalse(ran.get(), "a gated mob must not fire hurt abilities");
    }

    @Test
    void activeDispatchFires() {
        AtomicBoolean ran = new AtomicBoolean(false);

        MobHurtTrigger.dispatch(true, () -> ran.set(true));

        assertTrue(ran.get());
    }
}
