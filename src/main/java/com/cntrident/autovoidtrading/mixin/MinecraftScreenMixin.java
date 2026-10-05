package com.cntrident.autovoidtrading.mixin;

import com.cntrident.autovoidtrading.automation.AutomationManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class MinecraftScreenMixin {
    @Shadow
    private Screen screen;

    @Inject(method = "setScreen", at = @At("TAIL"))
    private void autoVoidTrading$hideExpectedScreen(Screen screen, CallbackInfo ci) {
        if (screen != null && AutomationManager.INSTANCE.shouldHideScreen(screen)) {
            this.screen = null;
            Minecraft.getInstance().mouseHandler.grabMouse();
        }
    }
}
