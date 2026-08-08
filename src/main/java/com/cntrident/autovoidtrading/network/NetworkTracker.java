package com.cntrident.autovoidtrading.network;

import java.util.HashMap;
import java.util.Map;

public final class NetworkTracker {
    private static long revision;
    private static long positionRevision;
    private static long openScreenRevision;
    private static int lastOpenedContainerId = -1;
    private static double lastPositionJumpSquared;
    private static boolean lastPositionJumpStartedInEndGateway;
    private static final Map<Integer, Update> updates = new HashMap<>();
    private static final Map<Integer, Long> contentUpdates = new HashMap<>();

    private record Update(long revision, int stateId) {
    }

    private NetworkTracker() {
    }

    public static synchronized void recordSlot(int containerId, int stateId) {
        revision++;
        updates.put(containerId, new Update(revision, stateId));
    }

    public static synchronized void recordContent(int containerId, int stateId) {
        revision++;
        updates.put(containerId, new Update(revision, stateId));
        contentUpdates.put(containerId, revision);
    }

    public static synchronized void recordPositionJump(double squaredDistance,
                                                       boolean startedInEndGateway) {
        positionRevision++;
        lastPositionJumpSquared = squaredDistance;
        lastPositionJumpStartedInEndGateway = startedInEndGateway;
    }

    public static synchronized void recordOpenScreen(int containerId) {
        openScreenRevision++;
        lastOpenedContainerId = containerId;
    }

    public static synchronized long revision() {
        return revision;
    }

    public static synchronized long positionRevision() {
        return positionRevision;
    }

    public static synchronized long openScreenRevision() {
        return openScreenRevision;
    }

    public static synchronized boolean openScreenAfter(long previous, int containerId) {
        return openScreenRevision > previous && lastOpenedContainerId == containerId;
    }

    public static synchronized double lastPositionJumpSquared() {
        return lastPositionJumpSquared;
    }

    public static synchronized boolean lastPositionJumpStartedInEndGateway() {
        return lastPositionJumpStartedInEndGateway;
    }

    public static synchronized boolean contentAfter(long previous, int containerId) {
        return contentUpdates.getOrDefault(containerId, Long.MIN_VALUE) > previous;
    }

    public static synchronized boolean confirmedAfter(long previous, int containerId,
                                                       int oldStateId, int currentStateId) {
        Update update = updates.get(containerId);
        return update != null && update.revision > previous
                && update.stateId != oldStateId && update.stateId == currentStateId;
    }
}
