package com.cntrident.autovoidtrading.network;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NetworkTrackerTest {
    @Test
    void distinguishesGenericCorrectionFromGatewayOriginJump() {
        NetworkTracker.recordPositionJump(4096.0, false);
        assertFalse(NetworkTracker.lastPositionJumpStartedInEndGateway());

        NetworkTracker.recordPositionJump(4096.0, true);
        assertTrue(NetworkTracker.lastPositionJumpStartedInEndGateway());
    }

    @Test
    void matchesOnlyTheExpectedOpenScreenPacketAfterBaseline() {
        long baseline = NetworkTracker.openScreenRevision();
        assertFalse(NetworkTracker.openScreenAfter(baseline, 12));

        NetworkTracker.recordOpenScreen(11);
        assertFalse(NetworkTracker.openScreenAfter(baseline, 12));
        assertTrue(NetworkTracker.openScreenAfter(baseline, 11));
    }
}
