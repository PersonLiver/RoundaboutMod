package net.hydra.jojomod.mixin.brainstorm;

import net.hydra.jojomod.event.powers.StandUser;
import net.hydra.jojomod.stand.powers.PowersBrainstorm;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;


@Mixin(LivingEntity.class)
public abstract class BrainstormSpreadMixin {

    @Inject(method = "hurt", at = @At("RETURN"))
    private void roundabout$brainstormSpread(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ()) {
            return;
        }
        LivingEntity victim = (LivingEntity) (Object) this;
        if (victim.level().isClientSide()) {
            return;
        }
        if (source.getEntity() instanceof LivingEntity attacker) {
            if (((StandUser) attacker).roundabout$getStandPowers() instanceof PowersBrainstorm powers) {
                powers.trySpreadBrainstorm(victim, source);
            }
        }
    }
}
