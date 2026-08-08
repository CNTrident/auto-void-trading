package com.cntrident.autovoidtrading.mixin;

import com.cntrident.autovoidtrading.automation.AutomationManager;
import com.mojang.blaze3d.platform.FramerateLimitTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FramerateLimitTracker.class)
public abstract class FramerateLimitTrackerMixin {
    @Inject(method = "getThrottleReason", at = @At("RETURN"), cancellable = true)
    private void autoVoidTrading$keepAutomationAwake(
            CallbackInfoReturnable<FramerateLimitTracker.FramerateThrottleReason> cir) {
        if (!AutomationManager.INSTANCE.isRunning()) return;

        FramerateLimitTracker.FramerateThrottleReason reason = cir.getReturnValue();
        if (reason == FramerateLimitTracker.FramerateThrottleReason.WINDOW_ICONIFIED
                || reason == FramerateLimitTracker.FramerateThrottleReason.SHORT_AFK
                || reason == FramerateLimitTracker.FramerateThrottleReason.LONG_AFK) {
            cir.setReturnValue(FramerateLimitTracker.FramerateThrottleReason.NONE);
        }
    }
}
