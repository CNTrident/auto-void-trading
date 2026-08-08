package com.cntrident.autovoidtrading.gui;

import com.cntrident.autovoidtrading.automation.AutomationManager;
import com.cntrident.autovoidtrading.inventory.InventorySnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

public final class OverlayRenderer {
    private OverlayRenderer() {
    }

    public static void extract(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !AutomationManager.INSTANCE.isRunning()) return;
        InventorySnapshot snapshot = AutomationManager.INSTANCE.emeraldSnapshot(client.player);
        Component first = Component.literal("§a绿宝石: " + snapshot.totalEmeralds()
                + " §7(背包 " + snapshot.directEmeralds() + " / 潜影盒 " + snapshot.shulkerEmeralds() + ")");
        Component second = Component.literal("§e" + AutomationManager.INSTANCE.progressText()
                + " §7- " + AutomationManager.INSTANCE.statusText());
        int width = Math.max(client.font.width(first), client.font.width(second)) + 10;
        graphics.fill(5, 5, 5 + width, 31, 0xA0000000);
        graphics.text(client.font, first, 10, 9, 0xFFFFFFFF, true);
        graphics.text(client.font, second, 10, 20, 0xFFFFFFFF, true);
    }
}
