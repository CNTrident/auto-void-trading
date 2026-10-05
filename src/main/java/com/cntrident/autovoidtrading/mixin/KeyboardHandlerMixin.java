package com.cntrident.autovoidtrading.mixin;

import com.cntrident.autovoidtrading.AutoVoidTradingClient;
import com.cntrident.autovoidtrading.automation.AutomationManager;
import com.cntrident.autovoidtrading.gui.ConfigScreen;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void autoVoidTrading$pressOnlyToggle(long window, int action, KeyEvent event, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (AutoVoidTradingClient.TOGGLE == null || !AutoVoidTradingClient.TOGGLE.matches(event)) {
            return;
        }
        // Do not intercept the key while a text field is being edited. Container screens remain
        // responsive, especially so an already-running automation can always be stopped there.
        if (!AutomationManager.INSTANCE.isRunning()
                && (client.gui.screen() instanceof ConfigScreen || isTyping(client.gui.screen()))) return;

        // Consume press/repeat/release for this key, but toggle only on the initial press.
        if (action == GLFW.GLFW_PRESS) AutomationManager.INSTANCE.toggle(client);
        ci.cancel();
    }

    private static boolean isTyping(Screen screen) {
        if (screen == null) return false;
        GuiEventListener focused = screen.getFocused();
        return focused instanceof EditBox;
    }
}
