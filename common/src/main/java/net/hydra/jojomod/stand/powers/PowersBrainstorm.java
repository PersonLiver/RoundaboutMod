package net.hydra.jojomod.stand.powers;

import com.google.common.collect.Lists;
import net.hydra.jojomod.client.ClientNetworking;
import net.hydra.jojomod.client.StandIcons;
import net.hydra.jojomod.event.AbilityIconInstance;
import net.hydra.jojomod.event.ModEffects;
import net.hydra.jojomod.event.index.PowerIndex;
import net.hydra.jojomod.event.index.SoundIndex;
import net.hydra.jojomod.event.powers.StandPowers;
import net.hydra.jojomod.mixin.brainstorm.BrainstormStrand;
import net.hydra.jojomod.mixin.brainstorm.HemolysisEffect;
import net.hydra.jojomod.sound.ModSounds;
import net.hydra.jojomod.stand.powers.elements.PowerContext;
import net.hydra.jojomod.stand.powers.presets.NewDashPreset;
import net.hydra.jojomod.util.S2CPacketUtil;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.Snowball;

import java.util.ArrayList;
import java.util.List;

public class PowersBrainstorm extends NewDashPreset {
    public PowersBrainstorm(LivingEntity self) {
        super(self);
    }



    private boolean BrainstormSpread = false;

    private static final int TOGGLE_COOLDOWN = 2;

    private static final int BRAINSTORM_DURATION = 200;

// Temp stuff: shows why a hit did or didn't spread. Note to self, set to false / remove when done.
    private static final boolean DEBUG = true;

    private void debug(String msg) {
        if (DEBUG && self instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.literal("[brainstorm] " + msg), true);
        }
    }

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

    // Spreads brain storm on melee and on every projectile except snowballs (arrows, eggs, tridents, knives and most other stuff that I am prob forgetting about). Only gives the first level of hemolysis and doesnot refresh the effect timer.

    public void trySpreadBrainstorm(LivingEntity victim, DamageSource source) {
        if (self.level().isClientSide() || victim.is(self)) {
            return;
        }
        if (!BrainstormSpread) {
            debug("hit seen, spread is OFF");
            return;
        }
        if (source.is(DamageTypes.THORNS)) {
            return;
        }

        Entity direct = source.getDirectEntity();
        boolean melee = direct == self;
        boolean projectile = direct instanceof Projectile && !(direct instanceof Snowball);
        if (!melee && !projectile) {
            debug("skipped, direct entity: " + direct);
            return;
        }

        if (!HemolysisEffect.canBleed(victim)) {
            debug("target can't bleed");
            return;
        }
        if (victim.hasEffect(ModEffects.BRAINSTORM_VIRUS)) {
            debug("already infected, not refreshing");
            return;
        }
        boolean applied = victim.addEffect(new MobEffectInstance(ModEffects.BRAINSTORM_VIRUS, BRAINSTORM_DURATION, 0));
        debug("applied = " + applied);
    }

    public boolean interceptDamageDealtEvent(DamageSource source, float amount, LivingEntity target) {
        trySpreadBrainstorm(target, source);
        return false;
    }

    public boolean interceptAttack() {
        return false;
    }

 

    private static final int SPREAD_COOLDOWN = 100;
    private static final int MAX_STRANDS = 3;

    private final List<BrainstormStrand> strands = new ArrayList<>();

    public void spreadVirus() {
        if (self.level().isClientSide() || !(self.level() instanceof ServerLevel sl)) {
            return;
        }
        if (this.onCooldown(PowerIndex.SKILL_2)) {
            return;
        }

        Direction heading = self.getDirection();
        BlockPos start = BrainstormStrand.findStart(sl, self.blockPosition().relative(heading));
        if (start == null) {
            debug("no surface in front to spread on");
            return;
        }

        strands.add(new BrainstormStrand(start, heading));
        while (strands.size() > MAX_STRANDS) {
            strands.remove(0).fizzle(sl); // If anyone is using this code as info for a stand, this if for getting rid of the oldest virus strand / it disappears
        }

        // placeholder sound, swap later
        playSoundIfPossible(self.level(), null, this.self.blockPosition(),
                ModSounds.PURPLE_HAZE_SPIT_EVENT, SoundSource.PLAYERS, 1.0F, 0.7F);

        this.setCooldown(PowerIndex.SKILL_2, SPREAD_COOLDOWN);
        if (self instanceof ServerPlayer sp) {
            S2CPacketUtil.sendCooldownSyncPacket(sp, PowerIndex.SKILL_2, SPREAD_COOLDOWN);
        }
    }

    private void tickStrands() {
        if (strands.isEmpty() || !(self.level() instanceof ServerLevel sl)) {
            return;
        }
        strands.removeIf(strand -> !strand.tick(sl, self));
    }

    @Override
    public void tickPower() {
        super.tickPower();
        if (!self.level().isClientSide()) {
            tickStrands();
        }
    }


    @Override
    public boolean setPowerOther(int move, int lastMove) {
        switch (move) {
            case PowerIndex.POWER_1 -> {
                toggleBrainstormSpread();
            }
            case PowerIndex.POWER_2 -> {
                spreadVirus();
            }
        }
        return super.setPowerOther(move, lastMove);
    }

    @Override
    public boolean isServerControlledCooldown(byte num) {
        if (num == PowerIndex.SKILL_1 || num == PowerIndex.SKILL_2) {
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
        // placeholder icons, note to self, DO NOT FORGET!!!
        setSkillIcon(context, x, y, 1, StandIcons.DANGER_YAP, PowerIndex.SKILL_1);
        setSkillIcon(context, x, y, 2, StandIcons.YAP_YAP, PowerIndex.SKILL_2);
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
                if (!onCooldown(PowerIndex.SKILL_2)) {
                    this.tryPowerPacket(PowerIndex.POWER_2);
                }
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
