package com.cntrident.autovoidtrading.mixin;

import com.cntrident.autovoidtrading.automation.AutomationManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftScreenMixin {
    @Inject(method = "setScreen", at = @At("TAIL"))
    private void autoVoidTrading$hideExpectedScreen(Screen screen, CallbackInfo ci) {
        Minecraft client = (Minecraft) (Object) this;
        if (screen != null && AutomationManager.INSTANCE.shouldHideScreen(screen)) {
            client.screen = null;
            client.mouseHandler.grabMouse();
        }
    }
}
