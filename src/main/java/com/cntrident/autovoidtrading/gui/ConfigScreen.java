package com.cntrident.autovoidtrading.gui;

import com.cntrident.autovoidtrading.config.ClientConfig;
import com.cntrident.autovoidtrading.inventory.InventorySnapshot;
import com.cntrident.autovoidtrading.inventory.InventoryUtils;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.List;

public final class ConfigScreen extends Screen {
    @Nullable private final Screen previous;
    private SuggestingEditBox targetBox;
    private SuggestingEditBox enchantmentBox;
    private EditBox cyclesBox;
    private boolean showScreens;
    private boolean showDebugMessages;

    public ConfigScreen(@Nullable Screen previous) {
        super(Component.translatable("gui.auto_void_trading.title"));
        this.previous = previous;
        this.showScreens = ClientConfig.get().showAutomationScreens;
        this.showDebugMessages = ClientConfig.get().showDebugMessages;
    }

    @Override
    protected void init() {
        int left = width / 2 - 130;
        int top = height / 2 - 115;
        List<String> itemIds = BuiltInRegistries.ITEM.keySet().stream()
                .map(Identifier::toString).sorted().toList();
        List<String> enchantmentIds = minecraft.level.registryAccess()
                .lookupOrThrow(Registries.ENCHANTMENT).keySet().stream()
                .map(Identifier::toString).sorted().toList();

        targetBox = new SuggestingEditBox(font, left, top + 25, 260, 20,
                Component.translatable("gui.auto_void_trading.target"), itemIds);
        targetBox.setMaxLength(160);
        targetBox.setValue(ClientConfig.get().targetItemId);
        addRenderableWidget(targetBox);

        enchantmentBox = new SuggestingEditBox(font, left, top + 70, 260, 20,
                Component.translatable("gui.auto_void_trading.enchantment"), enchantmentIds);
        enchantmentBox.setMaxLength(160);
        enchantmentBox.setValue(ClientConfig.get().enchantmentId);
        enchantmentBox.active = enchantedBookSelected();
        addRenderableWidget(enchantmentBox);

        cyclesBox = new EditBox(font, left, top + 115, 260, 20,
                Component.translatable("gui.auto_void_trading.cycles"));
        cyclesBox.setMaxLength(8);
        cyclesBox.setValue(Integer.toString(ClientConfig.get().cycleCount));
        addRenderableWidget(cyclesBox);

        addRenderableWidget(Button.builder(screenModeText(), button -> {
            showScreens = !showScreens;
            button.setMessage(screenModeText());
        }).pos(left, top + 145).size(126, 20).build());
        addRenderableWidget(Button.builder(debugMessagesText(), button -> {
            showDebugMessages = !showDebugMessages;
            button.setMessage(debugMessagesText());
        }).pos(left + 134, top + 145).size(126, 20).build());

        addRenderableWidget(Button.builder(Component.translatable("gui.auto_void_trading.advanced"), button -> {
            save(false);
            minecraft.gui.setScreen(new AdvancedConfigScreen(this));
        }).pos(left, top + 170).size(260, 20).build());

        addRenderableWidget(Button.builder(Component.translatable("gui.auto_void_trading.save"), button -> save())
                .pos(left, top + 195).size(126, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.auto_void_trading.cancel"), button -> onClose())
                .pos(left + 134, top + 195).size(126, 20).build());
    }

    private Component screenModeText() {
        return Component.translatable(showScreens
                ? "gui.auto_void_trading.show_screens.on"
                : "gui.auto_void_trading.show_screens.off");
    }

    private Component debugMessagesText() {
        return Component.translatable(showDebugMessages
                ? "gui.auto_void_trading.debug_messages.on"
                : "gui.auto_void_trading.debug_messages.off");
    }

    private boolean enchantedBookSelected() {
        Identifier id = Identifier.tryParse(targetBox == null ? "" : targetBox.getValue().trim());
        return id != null && BuiltInRegistries.ITEM.getValue(id) == Items.ENCHANTED_BOOK;
    }

    private void save() {
        save(true);
    }

    private void save(boolean close) {
        ClientConfig config = ClientConfig.get();
        config.targetItemId = targetBox.getValue().trim();
        config.enchantmentId = enchantmentBox.getValue().trim();
        try {
            config.cycleCount = Math.max(1, Integer.parseInt(cyclesBox.getValue().trim()));
        } catch (NumberFormatException exception) {
            config.cycleCount = 1;
        }
        config.showAutomationScreens = showScreens;
        config.showDebugMessages = showDebugMessages;
        ClientConfig.save();
        if (close && minecraft != null && minecraft.player != null) {
            minecraft.player.sendSystemMessage(Component.translatable("message.auto_void_trading.saved"));
        }
        if (close) onClose();
    }

    public static boolean validItemId(String value) {
        Identifier id = Identifier.tryParse(value == null ? "" : value.trim());
        return id != null && BuiltInRegistries.ITEM.containsKey(id);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        boolean book = enchantedBookSelected();
        enchantmentBox.active = book;
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        int left = width / 2 - 130;
        int top = height / 2 - 115;
        graphics.centeredText(font, title, width / 2, top - 5, 0xFFFFFFFF);
        graphics.text(font, Component.translatable("gui.auto_void_trading.target"), left, top + 13, 0xFFCCCCCC, false);
        boolean validItem = validItemId(targetBox.getValue());
        graphics.text(font, Component.translatable(validItem
                        ? "gui.auto_void_trading.valid" : "gui.auto_void_trading.invalid"),
                left, top + 48, validItem ? 0xFF55FF55 : 0xFFFF5555, false);

        graphics.text(font, Component.translatable("gui.auto_void_trading.enchantment"),
                left, top + 58, book ? 0xFFCCCCCC : 0xFF777777, false);
        if (book) {
            Identifier enchantment = Identifier.tryParse(enchantmentBox.getValue().trim());
            boolean validEnchant = enchantment != null && minecraft.level.registryAccess()
                    .lookupOrThrow(Registries.ENCHANTMENT).containsKey(enchantment);
            graphics.text(font, Component.translatable(validEnchant
                            ? "gui.auto_void_trading.enchantment_valid"
                            : "gui.auto_void_trading.enchantment_invalid"),
                    left, top + 93, validEnchant ? 0xFF55FF55 : 0xFFFF5555, false);
        }
        graphics.text(font, Component.translatable("gui.auto_void_trading.cycles"),
                left, top + 103, 0xFFCCCCCC, false);
        if (minecraft != null && minecraft.player != null) {
            InventorySnapshot snapshot = InventoryUtils.emeraldSnapshot(minecraft.player.getInventory());
            graphics.centeredText(font, Component.translatable("gui.auto_void_trading.emeralds",
                    snapshot.totalEmeralds(), snapshot.directEmeralds(), snapshot.shulkerEmeralds()),
                    width / 2, top + 222, 0xFF55FF55);
        }
        targetBox.extractSuggestionList(graphics, mouseX, mouseY);
        enchantmentBox.extractSuggestionList(graphics, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (targetBox != null && targetBox.clickSuggestion(event)) return true;
        if (enchantmentBox != null && enchantmentBox.clickSuggestion(event)) return true;
        return super.mouseClicked(event, doubleClick);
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
