package com.cntrident.autovoidtrading.automation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TradeBatchPlanTest {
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
