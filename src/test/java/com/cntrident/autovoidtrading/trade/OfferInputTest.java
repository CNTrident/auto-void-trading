package com.cntrident.autovoidtrading.trade;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OfferInputTest {
    @Test
    void acceptsEmeraldAndBookForEnchantedBookTrade() {
        assertEquals(18, OfferSelector.supportedInputEmeraldCost(
                18, true, 1, false));
    }

    @Test
    void acceptsAnySecondaryIngredient() {
        assertEquals(18, OfferSelector.supportedInputEmeraldCost(
                18, true, 4, false));
    }

    @Test
    void rejectsTradeWithoutEmeraldAsPrimaryInput() {
        assertEquals(-1, OfferSelector.supportedInputEmeraldCost(
                18, false, 1, false));
    }
}
