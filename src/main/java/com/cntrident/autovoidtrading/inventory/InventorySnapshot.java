package com.cntrident.autovoidtrading.inventory;

public record InventorySnapshot(int directEmeralds, int shulkerEmeralds) {
    public int totalEmeralds() {
        return directEmeralds + shulkerEmeralds;
    }
}
