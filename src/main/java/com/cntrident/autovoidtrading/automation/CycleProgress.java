package com.cntrident.autovoidtrading.automation;

public final class CycleProgress {
    private int requested = 1;
    private int completed;

    public void start(int requested) {
        this.requested = Math.max(1, requested);
        this.completed = 0;
    }

    public boolean finishOne() {
        completed++;
        return completed >= requested;
    }

    public int requested() {
        return requested;
    }

    public int completed() {
        return completed;
    }

    public int current() {
        return Math.min(completed + 1, requested);
    }
}
