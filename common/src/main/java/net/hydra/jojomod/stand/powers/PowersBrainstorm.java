package net.hydra.jojomod.stand.powers;

import com.google.common.collect.Lists;
import net.hydra.jojomod.client.ClientNetworking;
import net.hydra.jojomod.client.StandIcons;
import net.hydra.jojomod.event.AbilityIconInstance;
import net.hydra.jojomod.event.ModEffects;
import net.hydra.jojomod.event.index.PowerIndex;
import net.hydra.jojomod.event.index.SoundIndex;
import net.hydra.jojomod.event.powers.StandPowers;
import net.hydra.jojomod.sound.ModSounds;
import net.hydra.jojomod.stand.powers.elements.PowerContext;
import net.hydra.jojomod.stand.powers.presets.NewDashPreset;
import net.hydra.jojomod.util.S2CPacketUtil;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownEgg;

import java.util.List;

public class PowersBrainstorm extends NewDashPreset {
    public PowersBrainstorm(LivingEntity self) {
        super(self);
    }

    /* ---------------------------------------------------------------
     * Move 1 (Z): toggle brain storm spread
     *
     * Naming in Roundabout: PowerIndex.SKILL_1 is the cooldown / HUD slot,
     * PowerIndex.POWER_1 is the move id sent through tryPowerPacket and
     * received in setPowerOther (PowersPurpleHaze and PowersCalifornia both do this).
     * --------------------------------------------------------------- */

    private boolean BrainstormSpread = false;

    private static final int TOGGLE_COOLDOWN = 2;

    private static final int BRAINSTORM_DURATION = 200;

    public boolean isBrainstormSpreadOn() {
        return BrainstormSpread;
    }

    public void toggleBrainstormSpread() {
        if (this.onCooldown(PowerIndex.SKILL_1)) {
            return;
        }
        BrainstormSpread = !BrainstormSpread;

        // placeholder sound, swap later
        playSoundIfPossible(self.level(), null, this.self.blockPosition(),
                ModSounds.PURPLE_HAZE_SWITCH_POD_EVENT, SoundSource.PLAYERS,
                1.0F, BrainstormSpread ? 1.0F : 0.8F);

        this.setCooldown(PowerIndex.SKILL_1, TOGGLE_COOLDOWN);

        if (!self.level().isClientSide()) {
            saveDiscAndSync();
            if (self instanceof ServerPlayer sp) {
                S2CPacketUtil.sendCooldownSyncPacket(sp, PowerIndex.SKILL_1, TOGGLE_COOLDOWN);
                // temporary feedback so you can see the toggle works; move to a lang key later
                sp.displayClientMessage(
                        Component.literal("Brainstorm spread: " + (BrainstormSpread ? "ON" : "OFF")), true);
            }
        }
    }

    /**
     * Spreads brain storm on melee, arrows and eggs. Only applies level 1 and never
     * refreshes the timer: a victim that already has the virus is left alone.
     */
    public void trySpreadBrainstorm(LivingEntity victim, DamageSource source) {
        if (!BrainstormSpread || self.level().isClientSide() || victim.is(self)) {
            return;
        }
        if (source.is(DamageTypes.THORNS)) {
            return;
        }

        Entity direct = source.getDirectEntity();
        boolean melee = direct == self;
        boolean projectile = direct instanceof AbstractArrow || direct instanceof ThrownEgg;
        if (!melee && !projectile) {
            return;
        }

        if (victim.hasEffect(ModEffects.BRAINSTORM_VIRUS)) {
            return;
        }
        victim.addEffect(new MobEffectInstance(ModEffects.BRAINSTORM_VIRUS, BRAINSTORM_DURATION, 0));
    }

    /**
     * Roundabout's built-in "you dealt damage" hook (PowersCalifornia uses the same one),
     * so no mixin is needed. Return false to let the damage go through unchanged.
     */
    public boolean interceptDamageDealtEvent(DamageSource source, float amount, LivingEntity target) {
        trySpreadBrainstorm(target, source);
        return false;
    }

    @Override
    public boolean setPowerOther(int move, int lastMove) {
        switch (move) {
            case PowerIndex.POWER_1 -> {
                toggleBrainstormSpread();
            }
        }
        return super.setPowerOther(move, lastMove);
    }

    @Override
    public boolean isServerControlledCooldown(byte num) {
        if (num == PowerIndex.SKILL_1) {
            return true;
        }
        return super.isServerControlledCooldown(num);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("BrainstormSpread", BrainstormSpread);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("BrainstormSpread")) {
            BrainstormSpread = tag.getBoolean("BrainstormSpread");
        }
    }

    @Override
    public void renderIcons(GuiGraphics context, int x, int y) {
        super.renderIcons(context, x, y);
        // placeholder icon, note to self, DO NOT FORGET!!!
        setSkillIcon(context, x, y, 1, StandIcons.DANGER_YAP, PowerIndex.SKILL_1);
    }

    @Override
    public void powerActivate(PowerContext context) {
        switch (context) {
            case SKILL_1_NORMAL, SKILL_1_CROUCH -> {
                if (!onCooldown(PowerIndex.SKILL_1)) {
                    this.tryPowerPacket(PowerIndex.POWER_1);
                }
            }
            case SKILL_2_NORMAL, SKILL_2_CROUCH -> {

            }
            case SKILL_3_NORMAL, SKILL_3_CROUCH -> {

            }
            case SKILL_4_NORMAL, SKILL_4_CROUCH -> {

            }
        }
    }

    @Override
    /**Override to add disable config*/
    public boolean isStandEnabled() {
        return ClientNetworking.getAppropriateConfig().brainstormSettings.enableBrainstorm;
    }

    @Override
    public StandPowers generateStandPowers(LivingEntity entity) {
        return new PowersBrainstorm(entity);
    }

    public boolean canSummonStandAsEntity() {
        return false;
    }

    @Override
    public boolean rendersPlayer() {
        return true;
    }

    @Override
    public void tickStandRejection(MobEffectInstance effect) {
        if (!this.getSelf().level().isClientSide()) {
            if (effect.getDuration() == 15) {
                if (!(self instanceof Player pl && pl.isCreative())) {
                    self.addEffect(new MobEffectInstance(ModEffects.BLEED, 200));
                }
            }
        }
    }

    @Override
    public boolean isSecondaryStand() {
        return true;
    }

    protected Byte getSummonSound() {
        return SoundIndex.SUMMON_SOUND;
    }

    @Override
    public SoundEvent getSoundFromByte(byte soundChoice) {
        switch (soundChoice) {
            case SoundIndex.SUMMON_SOUND -> {
                return ModSounds.HEY_YA_SUMMON_EVENT;
            }
        }
        return super.getSoundFromByte(soundChoice);
    }

    public byte worthinessType() {
        return HUMANOID_WORTHY;
    }

    public Component getPosName(byte posID) {
        if (posID == 1) {
            return Component.translatable("idle.roundabout.hey_ya_2");
        } else {
            return Component.translatable("idle.roundabout.hey_ya_1");
        }
    }

    public List<AbilityIconInstance> drawGUIIcons(GuiGraphics context, float delta, int mouseX, int mouseY, int leftPos, int topPos, byte level, boolean bypass) {
        List<AbilityIconInstance> $$1 = Lists.newArrayList();

        $$1.add(drawSingleGUIIcon(context, 18, leftPos + 20, topPos + 80, 0, "ability.roundabout.danger_yap",
                "instruction.roundabout.press_skill", StandIcons.DANGER_YAP, 1, level, bypass));
        $$1.add(drawSingleGUIIcon(context, 18, leftPos + 20, topPos + 99, 0, "ability.roundabout.mining_yap",
                "instruction.roundabout.press_skill", StandIcons.MINING_YAP, 2, level, bypass));
        $$1.add(drawSingleGUIIcon(context, 18, leftPos + 20, topPos + 118, 0, "ability.roundabout.dodge",
                "instruction.roundabout.press_skill", StandIcons.DODGE, 3, level, bypass));
        $$1.add(drawSingleGUIIcon(context, 18, leftPos + 39, topPos + 80, 0, "ability.roundabout.yap_yap",
                "instruction.roundabout.press_skill", StandIcons.YAP_YAP, 4, level, bypass));
        return $$1;
    }
}
