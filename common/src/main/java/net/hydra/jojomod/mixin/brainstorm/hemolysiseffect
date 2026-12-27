package net.hydra.jojomod.mixin.brainstorm;

import net.hydra.jojomod.entity.corpses.FallenMob;
import net.hydra.jojomod.entity.stand.StandEntity;
import net.hydra.jojomod.event.ModEffects;
import net.hydra.jojomod.event.powers.ModDamageTypes;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;


public class HemolysisEffect extends MobEffect {
    public static final int MAX_AMPLIFIER = 3;            // level IV
    public static final int BLEED_AMPLIFIER = 2;          // level III and up keeps bleeding
    public static final int FIRST_INFECTION_DURATION = 200;
    public static final int REFRESH_DURATION = 300;
    public static final float PROJECTILE_BONUS_PER_LEVEL = 0.2F;

    private static final int PULSE_INTERVAL = 100;
    private static final int PULSE_OFFSET = 40;            // pulses land at duration 140, 40, ...
    private static final double SPREAD_RADIUS = 3.5;
    private static final float PULSE_UPGRADE_CHANCE = 0.6F;

    private static final DustParticleOptions BLOOD =
            new DustParticleOptions(new Vector3f(0.55F, 0.04F, 0.12F), 1.2F);

    public HemolysisEffect() {
        super(MobEffectCategory.HARMFUL, 0x7A0B1C);
    }

    @Override
    public boolean isDurationEffectTick(int duration, int amplifier) {
        return duration % 20 == 0;
    }

    @Override
    public void applyEffectTick(LivingEntity entity, int amplifier) {
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        if (!canBleed(entity)) {
            return;
        }

        float damage = 1.0F + 0.5F * amplifier;
        entity.hurt(ModDamageTypes.of(level, ModDamageTypes.BRAINSTORM_VIRUS), damage);

        if (entity.isDeadOrDying()) {
            meltIntoFlesh(level, entity);
            return;
        }

        if (amplifier >= BLEED_AMPLIFIER) {
            entity.addEffect(new MobEffectInstance(ModEffects.BLEED, 40));
        }

        MobEffectInstance mine = entity.getEffect(this);
        if (mine != null && mine.getDuration() % PULSE_INTERVAL == PULSE_OFFSET) {
            pulse(level, entity, mine);
        }
    }

    private void pulse(ServerLevel level, LivingEntity entity, MobEffectInstance mine) {
        // placeholder visual, swap for a small entity once the model exists
        double ox = (level.random.nextDouble() - 0.5) * 1.6;
        double oz = (level.random.nextDouble() - 0.5) * 1.6;
        level.sendParticles(BLOOD, entity.getX() + ox, entity.getY() + 0.2, entity.getZ() + oz,
                12, 0.25, 0.15, 0.25, 0.0);

        int amp = mine.getAmplifier();
        if (amp < MAX_AMPLIFIER && level.random.nextFloat() < PULSE_UPGRADE_CHANCE) {
            entity.addEffect(new MobEffectInstance(this,
                    Math.max(mine.getDuration(), REFRESH_DURATION), amp + 1));
        }

        AABB area = entity.getBoundingBox().inflate(SPREAD_RADIUS);
        for (LivingEntity other : level.getEntitiesOfClass(LivingEntity.class, area)) {
            if (other == entity || other instanceof Player || !other.isAlive()
                    || other.hasEffect(this) || !canBleed(other)) {
                continue;
            }
            other.addEffect(new MobEffectInstance(this, FIRST_INFECTION_DURATION, 0));
        }
    }

    /** Placeholder for the melted flesh pile. Replace with whatever Ratt uses. */
    private void meltIntoFlesh(ServerLevel level, LivingEntity entity) {
        level.sendParticles(ParticleTypes.CRIMSON_SPORE,
                entity.getX(), entity.getY() + 0.3, entity.getZ(),
                25, 0.4, 0.2, 0.4, 0.02);
    }

    public static boolean canBleed(LivingEntity e) {
        if (e instanceof StandEntity || e instanceof FallenMob) {
            return false;
        }
        if (e.getMobType() == MobType.UNDEAD) {
            return false;
        }
        return !(e instanceof IronGolem || e instanceof SnowGolem || e instanceof Blaze
                || e instanceof Slime || e instanceof Ghast || e instanceof Allay
                || e instanceof Vex || e instanceof Shulker || e instanceof ArmorStand);
    }

    /** First infection only. Never refreshes (used by the Z toggle). */
    public static boolean infectIfAbsent(LivingEntity e) {
        if (!canBleed(e) || e.hasEffect(ModEffects.BRAINSTORM_VIRUS)) {
            return false;
        }
        return e.addEffect(new MobEffectInstance(ModEffects.BRAINSTORM_VIRUS, FIRST_INFECTION_DURATION, 0));
    }

    /** Infects, or raises the level by one and refreshes (used by strands). */
    public static void infectOrEscalate(LivingEntity e) {
        if (!canBleed(e)) {
            return;
        }
        MobEffectInstance cur = e.getEffect(ModEffects.BRAINSTORM_VIRUS);
        if (cur == null) {
            e.addEffect(new MobEffectInstance(ModEffects.BRAINSTORM_VIRUS, FIRST_INFECTION_DURATION, 0));
        } else if (cur.getAmplifier() < MAX_AMPLIFIER) {
            e.addEffect(new MobEffectInstance(ModEffects.BRAINSTORM_VIRUS,
                    Math.max(cur.getDuration(), REFRESH_DURATION), cur.getAmplifier() + 1));
        }
    }
}
