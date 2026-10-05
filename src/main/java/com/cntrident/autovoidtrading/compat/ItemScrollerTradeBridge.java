package com.cntrident.autovoidtrading.compat;

import com.cntrident.autovoidtrading.mixin.GuiAccessor;
import fi.dy.masa.itemscroller.util.InventoryUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;

public final class ItemScrollerTradeBridge {
    private ItemScrollerTradeBridge() {
    }

    public static void tradeEverythingPossible(Minecraft client, MerchantScreen screen,
                                               int visibleTradeIndex, boolean keepVisible) {
        Screen previous = client.gui.screen();
        GuiAccessor gui = (GuiAccessor) client.gui;
        gui.autoVoidTrading$setScreenDirectly(screen);
        try {
            InventoryUtils.villagerTradeEverythingPossibleWithTrade(visibleTradeIndex);
        } finally {
            gui.autoVoidTrading$setScreenDirectly(keepVisible ? screen : previous == screen ? null : previous);
        }
    }
}
