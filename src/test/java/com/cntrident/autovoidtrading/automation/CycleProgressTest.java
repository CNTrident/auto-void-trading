package com.cntrident.autovoidtrading.automation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CycleProgressTest {
    @Test
    void stopsOnlyAfterRequestedCompleteCycles() {
        CycleProgress progress = new CycleProgress();
        progress.start(3);
        assertEquals(1, progress.current());
        assertFalse(progress.finishOne());
        assertEquals(2, progress.current());
        assertFalse(progress.finishOne());
        assertTrue(progress.finishOne());
        assertEquals(3, progress.completed());
    }

    @Test
    void restartResetsProgressAndClampsInvalidCount() {
        CycleProgress progress = new CycleProgress();
        progress.start(2);
        progress.finishOne();
        progress.start(0);
        assertEquals(0, progress.completed());
        assertEquals(1, progress.requested());
    }
}
