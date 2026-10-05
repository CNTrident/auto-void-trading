package com.cntrident.autovoidtrading;

import com.cntrident.autovoidtrading.automation.AutomationManager;
import com.cntrident.autovoidtrading.config.ClientConfig;
import com.cntrident.autovoidtrading.gui.ConfigScreen;
import com.cntrident.autovoidtrading.gui.OverlayRenderer;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.logging.LogUtils;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

public final class AutoVoidTradingClient implements ClientModInitializer {
    public static final String MOD_ID = "auto_void_trading";
    public static final Logger LOGGER = LogUtils.getLogger();
    public static KeyMapping OPEN_CONFIG;
    public static KeyMapping TOGGLE;

    @Override
    public void onInitializeClient() {
        ClientConfig.load();
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(MOD_ID, "main"));
        OPEN_CONFIG = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.auto_void_trading.open_config", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, category));
        TOGGLE = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.auto_void_trading.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_GRAVE_ACCENT, category));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (OPEN_CONFIG.consumeClick()) {
                if (!AutomationManager.INSTANCE.isRunning()) client.gui.setScreen(new ConfigScreen(client.gui.screen()));
            }
            AutomationManager.INSTANCE.tick(client);
            if (AutomationManager.INSTANCE.isRunning()) {
                client.getFramerateLimitTracker().onInputReceived();
            }
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "status"),
                (graphics, delta) -> OverlayRenderer.extract(graphics));
        LOGGER.info("Auto Void Trading initialized");
    }
}
