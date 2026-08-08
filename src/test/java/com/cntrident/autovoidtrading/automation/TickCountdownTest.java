package com.cntrident.autovoidtrading.automation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TickCountdownTest {
    @Test
    void sixTickDelayDoesNotFinishEarly() {
        TickCountdown countdown = new TickCountdown();
        countdown.arm(6);
        for (int tick = 0; tick < 5; tick++) {
            assertFalse(countdown.tick(), "finished at tick " + (tick + 1));
        }
        assertEquals(1, countdown.remaining());
        assertTrue(countdown.tick());
        assertEquals(0, countdown.remaining());
    }
}
