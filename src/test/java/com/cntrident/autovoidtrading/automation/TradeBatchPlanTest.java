package com.cntrident.autovoidtrading.automation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TradeBatchPlanTest {
    @Test void usesEveryAffordableTradeAndRetainsIndivisibleRemainder() {
        assertEquals(5, TradeBatchPlan.limitByResources(12, new int[]{18}, new int[]{100}));
        assertEquals(0, TradeBatchPlan.limitByResources(12, new int[]{18}, new int[]{17}));
        assertEquals(12, TradeBatchPlan.limitByResources(12, new int[]{18}, new int[]{1000}));
    }
    @Test void bothIngredientsLimitTheBatch() {
        assertEquals(3, TradeBatchPlan.limitByResources(12, new int[]{2, 1}, new int[]{10, 3}));
        assertEquals(0, TradeBatchPlan.limitByResources(12, new int[]{2, 1}, new int[]{10, 0}));
        assertEquals(2, TradeBatchPlan.limitByResources(12, new int[]{4}, new int[]{11}));
    }
    @Test void excessEmeraldsDoNotRequestAnUnpayableFinalDualIngredientTrade() {
        int emeralds = 64, books = 2, completed = 0;
        int batch = TradeBatchPlan.limitByResources(12, new int[]{2, 1}, new int[]{emeralds, books});
        assertEquals(2, batch);
        while (TradeBatchPlan.limitByResources(1, new int[]{2, 1}, new int[]{emeralds, books}) > 0) {
            emeralds -= 2; books--; completed++;
        }
        assertEquals(batch, completed); assertEquals(60, emeralds); assertEquals(0, books);
    }
    @Test
    void plansEveryRemainingUse() {
        TradeBatchPlan plan = TradeBatchPlan.toOfferLimit(3, 12, 18, 1);
        assertEquals(9, plan.trades());
        assertEquals(162, plan.emeralds());
        assertEquals(9, plan.producedItems());
    }

    @Test
    void rejectsAnExhaustedOffer() {
        assertThrows(IllegalArgumentException.class,
                () -> TradeBatchPlan.toOfferLimit(12, 12, 18, 1));
    }
}
