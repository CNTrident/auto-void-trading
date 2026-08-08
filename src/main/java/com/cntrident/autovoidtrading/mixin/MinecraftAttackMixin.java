package com.cntrident.autovoidtrading.mixin;

import com.cntrident.autovoidtrading.automation.AutomationManager;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MinecraftAttackMixin {
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void autoVoidTrading$blockAttackStart(CallbackInfoReturnable<Boolean> cir) {
        if (AutomationManager.INSTANCE.shouldBlockAttack()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void autoVoidTrading$blockHeldAttack(boolean attacking, CallbackInfo ci) {
        if (!AutomationManager.INSTANCE.shouldBlockAttack()) return;
        Minecraft client = (Minecraft) (Object) this;
        if (client.gameMode != null) client.gameMode.stopDestroyBlock();
        ci.cancel();
    }
}
