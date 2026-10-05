package com.cntrident.autovoidtrading.gui;

import com.cntrident.autovoidtrading.config.ClientConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.time.Duration;

public final class AdvancedConfigScreen extends Screen {
    private record Setting(String key, String translationKey) {
    }

    private static final List<List<Setting>> SETTING_PAGES = List.of(
            List.of(),
            List.of(
                    new Setting("menuTimeoutTicks", "gui.auto_void_trading.setting.menu_timeout"),
                    new Setting("syncTimeoutTicks", "gui.auto_void_trading.setting.sync_timeout"),
                    new Setting("gatewayArmTicks", "gui.auto_void_trading.setting.gateway_arm"),
                    new Setting("postTeleportTradeDelayTicks", "gui.auto_void_trading.setting.trade_delay"),
                    new Setting("trappedChestResponseTicks", "gui.auto_void_trading.setting.chest_response"),
                    new Setting("postChestGatewayTimeoutTicks", "gui.auto_void_trading.setting.chest_gateway"),
                    new Setting("nextRoundVerifyTicks", "gui.auto_void_trading.setting.round_verify")),
            List.of(
                    new Setting("trappedChestOpenTicks", "gui.auto_void_trading.setting.chest_open"),
                    new Setting("merchantRetryTicks", "gui.auto_void_trading.setting.merchant_retry"),
                    new Setting("boxCloseFallbackTicks", "gui.auto_void_trading.setting.box_close"),
                    new Setting("maxTrappedChestAttempts", "gui.auto_void_trading.setting.chest_attempts"),
                    new Setting("gatewaySearchRadius", "gui.auto_void_trading.setting.gateway_radius"),
                    new Setting("verticalLagWarningDistance", "gui.auto_void_trading.setting.vertical_warning"),
                    new Setting("teleportDistance", "gui.auto_void_trading.setting.teleport_distance")),
            List.of(
                    new Setting("villagerSearchDistance", "gui.auto_void_trading.setting.villager_distance"),
                    new Setting("trappedChestSearchDistance", "gui.auto_void_trading.setting.chest_distance"),
                    new Setting("trappedChestSearchTicks", "gui.auto_void_trading.setting.chest_search_wait")),
            List.of(new Setting("returnCooldownSeconds", "gui.auto_void_trading.setting.return_cooldown"))
    );

    private static final List<String> STAGES = List.of(
            "gui.auto_void_trading.stage.1", "gui.auto_void_trading.stage.2",
            "gui.auto_void_trading.stage.3", "gui.auto_void_trading.stage.4",
            "gui.auto_void_trading.stage.5", "gui.auto_void_trading.stage.6",
            "gui.auto_void_trading.stage.7", "gui.auto_void_trading.stage.8",
            "gui.auto_void_trading.stage.9", "gui.auto_void_trading.stage.10"
    );
    private static final List<String> PAGE_TITLES = List.of(
            "gui.auto_void_trading.page.stages",
            "gui.auto_void_trading.page.timing",
            "gui.auto_void_trading.page.retries",
            "gui.auto_void_trading.page.distances",
            "gui.auto_void_trading.page.return"
    );

    @Nullable private final Screen previous;
    private final Map<String, String> values = new LinkedHashMap<>();
    private final Map<String, EditBox> fields = new LinkedHashMap<>();
    private int page;

    public AdvancedConfigScreen(@Nullable Screen previous) {
        super(Component.translatable("gui.auto_void_trading.advanced_title"));
        this.previous = previous;
        loadValues(ClientConfig.get());
    }

    @Override
    protected void init() {
        fields.clear();
        int left = width / 2 - 145;
        int top = 30;
        List<Setting> settings = SETTING_PAGES.get(page);
        for (int index = 0; index < settings.size(); index++) {
            Setting setting = settings.get(index);
            int y = top + index * 23;
            EditBox box = new EditBox(font, left + 205, y, 85, 20,
                    Component.translatable(setting.translationKey()));
            box.setMaxLength(12);
            box.setValue(values.get(setting.key()));
            box.setTooltip(Tooltip.create(Component.translatable(
                    setting.translationKey() + ".description")));
            box.setTooltipDelay(Duration.ofMillis(250));
            fields.put(setting.key(), box);
            addRenderableWidget(box);
        }

        int bottom = height - 28;
        addRenderableWidget(Button.builder(Component.literal("<"), button -> changePage(-1))
                .pos(width / 2 - 145, bottom).size(36, 20).build());
        addRenderableWidget(Button.builder(Component.literal(">"), button -> changePage(1))
                .pos(width / 2 - 105, bottom).size(36, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.auto_void_trading.save"), button -> save())
                .pos(width / 2 - 60, bottom).size(96, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.auto_void_trading.back"), button -> onClose())
                .pos(width / 2 + 42, bottom).size(103, 20).build());
    }

    private void changePage(int direction) {
        captureFields();
        page = Math.floorMod(page + direction, SETTING_PAGES.size());
        rebuildWidgets();
    }

    private void captureFields() {
        fields.forEach((key, box) -> values.put(key, box.getValue().trim()));
    }

    private void save() {
        captureFields();
        ClientConfig config = ClientConfig.get();
        config.menuTimeoutTicks = integer("menuTimeoutTicks", config.menuTimeoutTicks);
        config.syncTimeoutTicks = integer("syncTimeoutTicks", config.syncTimeoutTicks);
        config.gatewayArmTicks = integer("gatewayArmTicks", config.gatewayArmTicks);
        config.postTeleportTradeDelayTicks = integer("postTeleportTradeDelayTicks", config.postTeleportTradeDelayTicks);
        config.returnCooldownSeconds = decimal("returnCooldownSeconds", config.returnCooldownSeconds);
        config.trappedChestResponseTicks = integer("trappedChestResponseTicks", config.trappedChestResponseTicks);
        config.trappedChestSearchTicks = integer("trappedChestSearchTicks", config.trappedChestSearchTicks);
        config.postChestGatewayTimeoutTicks = integer("postChestGatewayTimeoutTicks", config.postChestGatewayTimeoutTicks);
        config.nextRoundVerifyTicks = integer("nextRoundVerifyTicks", config.nextRoundVerifyTicks);
        config.trappedChestOpenTicks = integer("trappedChestOpenTicks", config.trappedChestOpenTicks);
        config.merchantRetryTicks = integer("merchantRetryTicks", config.merchantRetryTicks);
        config.boxCloseFallbackTicks = integer("boxCloseFallbackTicks", config.boxCloseFallbackTicks);
        config.maxTrappedChestAttempts = integer("maxTrappedChestAttempts", config.maxTrappedChestAttempts);
        config.gatewaySearchRadius = integer("gatewaySearchRadius", config.gatewaySearchRadius);
        config.verticalLagWarningDistance = decimal("verticalLagWarningDistance", config.verticalLagWarningDistance);
        config.teleportDistance = decimal("teleportDistance", config.teleportDistance);
        config.villagerSearchDistance = decimal("villagerSearchDistance", config.villagerSearchDistance);
        config.trappedChestSearchDistance = decimal("trappedChestSearchDistance", config.trappedChestSearchDistance);
        ClientConfig.save();
        loadValues(config);
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.sendSystemMessage(Component.translatable("message.auto_void_trading.saved"));
        }
        rebuildWidgets();
    }

    private int integer(String key, int fallback) {
        try {
            return Integer.parseInt(values.get(key));
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    private double decimal(String key, double fallback) {
        try {
            return Double.parseDouble(values.get(key));
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    private void loadValues(ClientConfig config) {
        values.put("menuTimeoutTicks", Integer.toString(config.menuTimeoutTicks));
        values.put("syncTimeoutTicks", Integer.toString(config.syncTimeoutTicks));
        values.put("gatewayArmTicks", Integer.toString(config.gatewayArmTicks));
        values.put("postTeleportTradeDelayTicks", Integer.toString(config.postTeleportTradeDelayTicks));
        values.put("returnCooldownSeconds", Double.toString(config.returnCooldownSeconds));
        values.put("trappedChestResponseTicks", Integer.toString(config.trappedChestResponseTicks));
        values.put("trappedChestSearchTicks", Integer.toString(config.trappedChestSearchTicks));
        values.put("postChestGatewayTimeoutTicks", Integer.toString(config.postChestGatewayTimeoutTicks));
        values.put("nextRoundVerifyTicks", Integer.toString(config.nextRoundVerifyTicks));
        values.put("trappedChestOpenTicks", Integer.toString(config.trappedChestOpenTicks));
        values.put("merchantRetryTicks", Integer.toString(config.merchantRetryTicks));
        values.put("boxCloseFallbackTicks", Integer.toString(config.boxCloseFallbackTicks));
        values.put("maxTrappedChestAttempts", Integer.toString(config.maxTrappedChestAttempts));
        values.put("gatewaySearchRadius", Integer.toString(config.gatewaySearchRadius));
        values.put("verticalLagWarningDistance", Double.toString(config.verticalLagWarningDistance));
        values.put("teleportDistance", Double.toString(config.teleportDistance));
        values.put("villagerSearchDistance", Double.toString(config.villagerSearchDistance));
        values.put("trappedChestSearchDistance", Double.toString(config.trappedChestSearchDistance));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(font, title, width / 2, 12, 0xFFFFFFFF);
        graphics.centeredText(font, Component.translatable("gui.auto_void_trading.advanced_page",
                page + 1, SETTING_PAGES.size(), Component.translatable(PAGE_TITLES.get(page))),
                width / 2, 23, 0xFFAAAAAA);
        int left = width / 2 - 145;
        if (page == 0) {
            for (int index = 0; index < STAGES.size(); index++) {
                graphics.text(font, Component.translatable(STAGES.get(index)), left, 40 + index * 16,
                        0xFFDDDDDD, false);
            }
        } else {
            List<Setting> settings = SETTING_PAGES.get(page);
            for (int index = 0; index < settings.size(); index++) {
                graphics.text(font, Component.translatable(settings.get(index).translationKey()),
                        left, 36 + index * 23, 0xFFCCCCCC, false);
            }
            graphics.text(font, Component.translatable("gui.auto_void_trading.setting_hint"),
                    left, height - 42, 0xFF888888, false);
        }
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.gui.setScreen(previous);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
