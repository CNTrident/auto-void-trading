package com.cntrident.autovoidtrading.trade;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OfferScoreTest {
    @Test
    void comparesEmeraldCostPerOutputBeforeTotalCost() {
        OfferSelector.Score fourForTwo = new OfferSelector.Score(4, 2, 7);
        OfferSelector.Score threeForOne = new OfferSelector.Score(3, 1, 1);
        assertTrue(fourForTwo.compareTo(threeForOne) < 0);
    }

    @Test
    void tiesUseTotalCostThenOriginalIndex() {
        List<OfferSelector.Score> scores = new java.util.ArrayList<>(List.of(
                new OfferSelector.Score(4, 2, 5),
                new OfferSelector.Score(2, 1, 9),
                new OfferSelector.Score(2, 1, 3)));
        scores.sort(null);
        assertEquals(3, scores.getFirst().index());
    }
}
