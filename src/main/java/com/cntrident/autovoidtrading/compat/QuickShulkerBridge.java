package com.cntrident.autovoidtrading.compat;

import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Method;

public final class QuickShulkerBridge {
    private static Method checkAndSend;
    private static boolean resolved;

    private QuickShulkerBridge() {
    }

    public static boolean open(ItemStack box, int inventoryMenuSlot) {
        resolve();
        if (checkAndSend == null) return false;
        try {
            return Boolean.TRUE.equals(checkAndSend.invoke(null, box, inventoryMenuSlot));
        } catch (ReflectiveOperationException | RuntimeException exception) {
            return false;
        }
    }

    public static boolean available() {
        resolve();
        return checkAndSend != null;
    }

    private static synchronized void resolve() {
        if (resolved) return;
        resolved = true;
        try {
            Class<?> type = Class.forName("net.kyrptonaught.quickshulker.client.ClientUtil");
            checkAndSend = type.getMethod("CheckAndSend", ItemStack.class, int.class);
        } catch (ReflectiveOperationException exception) {
            checkAndSend = null;
        }
    }
}
