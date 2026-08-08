package com.cntrident.autovoidtrading.automation;

public final class TickCountdown {
    private int remaining;

    public void arm(int ticks) {
        remaining = Math.max(0, ticks);
    }

    public boolean tick() {
        if (remaining > 0) remaining--;
        return remaining == 0;
    }

    public int remaining() {
        return remaining;
    }
}
