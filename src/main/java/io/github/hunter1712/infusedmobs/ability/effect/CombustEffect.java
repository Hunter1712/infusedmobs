package io.github.hunter1712.infusedmobs.ability.effect;

import io.github.hunter1712.infusedmobs.config.ModConfig;
import io.github.hunter1712.infusedmobs.platform.Platform;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Detonates a Combust blast around the dying mob: distance-falloff damage
 * to nearby living entities plus explosion sound, no particles or block damage.
 * Mirrors {@link SplitEffect}: the Ability pool registers, this module hits.
 * Power, radius factor, and falloff numbers come from the per-Ability config.
 */
public final class CombustEffect {

    private CombustEffect() {}

    /**
     * Explodes around the given mob. Does nothing off-server.
     *
     * @param mob the dying mob
     */
    public static void apply(Mob mob) {
        if (!(mob.level() instanceof ServerLevel level)) return;
        // Gamerule Gate owned by MobDeathTrigger dispatch — effects assume
        // permission to act when reached through it.
        ModConfig.CombustConfig combust = ModConfig.get().abilities().combust();
        double radius = combust.explosionPower() * combust.radiusFactor();
        var entities = level.getEntities(mob, mob.getBoundingBox().inflate(radius));
        var dmgSource = level.damageSources().explosion(null, null);
        for (var entity : entities) {
            if (entity instanceof LivingEntity living && entity != mob) {
                double dist = entity.distanceTo(mob);
                if (dist <= radius && lineOfSight(level, mob.getEyePosition(), living.getEyePosition(), mob)) {
                    Platform.hooks().hurtFromExplosion(living, level, dmgSource,
                            damageFor(dist, radius, combust.baseDamage(), combust.minimumDamage()));
                }
            }
        }
        // Explosion sound without particles or block damage
        level.playSound(null, mob.getX(), mob.getY(), mob.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 1.0f, 1.0f);
    }

    /**
     * Pure falloff behind {@link #apply}: linear from the configured base at
     * point-blank to the configured minimum at the rim. Plain arithmetic so
     * unit tests pin the curve without bootstrap.
     */
    static float damageFor(double dist, double radius, double baseDamage, double minimumDamage) {
        return Math.max((float) (baseDamage * (1.0 - dist / radius)), (float) minimumDamage);
    }

    /**
     * True when no solid block stands between the two points: death effects
     * reach by blast and inheritance, not through walls. The ray is
     * block-only (fluids never shield), from eye to eye.
     */
    static boolean lineOfSight(ServerLevel level, Vec3 from, Vec3 to, Entity ignored) {
        var hit = level.clip(new ClipContext(from, to,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ignored));
        return !obstructed(hit, from, to);
    }

    /** Pure wall decision behind {@link #lineOfSight}: a block hit strictly before the target obstructs. */
    static boolean obstructed(HitResult hit, Vec3 from, Vec3 to) {
        if (hit.getType() != HitResult.Type.BLOCK) return false;
        return hit.getLocation().distanceTo(from) < from.distanceTo(to) - 1e-4;
    }
}
