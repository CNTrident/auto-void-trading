package com.cntrident.autovoidtrading.config;

import com.cntrident.autovoidtrading.AutoVoidTradingClient;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ClientConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir()
            .resolve("auto_void_trading.json");
    private static ClientConfig instance = new ClientConfig();

    public String targetItemId = "minecraft:enchanted_book";
    public String enchantmentId = "minecraft:mending";
    public int cycleCount = 1;
    public boolean showAutomationScreens = false;
    public boolean showDebugMessages = false;
    public int menuTimeoutTicks = 100;
    public int syncTimeoutTicks = 80;
    public int gatewayArmTicks = 20;
    public int postTeleportTradeDelayTicks = 6;
    public double returnCooldownSeconds = 2.0;
    public int trappedChestResponseTicks = 200;
    public int trappedChestSearchTicks = 600;
    public int postChestGatewayTimeoutTicks = 100;
    public int nextRoundVerifyTicks = 20;
    public int trappedChestOpenTicks = 1;
    public int merchantRetryTicks = 2;
    public int boxCloseFallbackTicks = 1;
    public int maxTrappedChestAttempts = 5;
    public int gatewaySearchRadius = 2;
    public double verticalLagWarningDistance = 10.0;
    public double teleportDistance = 64.0;
    public double villagerSearchDistance = 4.0;
    public double trappedChestSearchDistance = 6.0;

    public static ClientConfig get() {
        return instance;
    }

    public static void load() {
        if (!Files.isRegularFile(PATH)) {
            save();
            return;
        }
        try (Reader reader = Files.newBufferedReader(PATH)) {
            ClientConfig loaded = GSON.fromJson(reader, ClientConfig.class);
            if (loaded != null) {
                loaded.sanitize();
                instance = loaded;
            }
        } catch (IOException | RuntimeException exception) {
            AutoVoidTradingClient.LOGGER.error("Failed to load Auto Void Trading config", exception);
        }
    }

    public static void save() {
        instance.sanitize();
        try {
            Files.createDirectories(PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(PATH)) {
                GSON.toJson(instance, writer);
            }
        } catch (IOException exception) {
            AutoVoidTradingClient.LOGGER.error("Failed to save Auto Void Trading config", exception);
        }
    }

    private void sanitize() {
        targetItemId = targetItemId == null ? "" : targetItemId.trim();
        enchantmentId = enchantmentId == null ? "" : enchantmentId.trim();
        cycleCount = Math.max(1, cycleCount);
        menuTimeoutTicks = clamp(menuTimeoutTicks, 20, 1200);
        syncTimeoutTicks = clamp(syncTimeoutTicks, 20, 1200);
        gatewayArmTicks = clamp(gatewayArmTicks, 1, 200);
        postTeleportTradeDelayTicks = clamp(postTeleportTradeDelayTicks, 1, 200);
        returnCooldownSeconds = com.cntrident.autovoidtrading.automation.ReturnGate.sanitizeSeconds(returnCooldownSeconds);
        trappedChestResponseTicks = clamp(trappedChestResponseTicks, 20, 200);
        trappedChestSearchTicks = clamp(trappedChestSearchTicks, 20, 2400);
        postChestGatewayTimeoutTicks = clamp(postChestGatewayTimeoutTicks, 20, 600);
        nextRoundVerifyTicks = clamp(nextRoundVerifyTicks, 1, 600);
        trappedChestOpenTicks = clamp(trappedChestOpenTicks, 1, 20);
        merchantRetryTicks = clamp(merchantRetryTicks, 1, 100);
        boxCloseFallbackTicks = clamp(boxCloseFallbackTicks, 1, 20);
        maxTrappedChestAttempts = clamp(maxTrappedChestAttempts, 1, 20);
        gatewaySearchRadius = clamp(gatewaySearchRadius, 0, 8);
        verticalLagWarningDistance = clamp(verticalLagWarningDistance, 1.0, 256.0);
        teleportDistance = clamp(teleportDistance, 8.0, 1024.0);
        villagerSearchDistance = clamp(villagerSearchDistance, 1.0, 8.0);
        trappedChestSearchDistance = clamp(trappedChestSearchDistance, 1.0, 12.0);
    }

    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static double clamp(double value, double minimum, double maximum) {
        if (!Double.isFinite(value)) return minimum;
        return Math.max(minimum, Math.min(maximum, value));
    }
}
