package com.cntrident.autovoidtrading.inventory;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InventorySnapshotTest {
    @Test
    void totalIncludesDirectAndShulkerEmeralds() {
        assertEquals(91, new InventorySnapshot(27, 64).totalEmeralds());
    }
}
