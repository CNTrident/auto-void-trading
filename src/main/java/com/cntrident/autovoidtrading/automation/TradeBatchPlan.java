package com.cntrident.autovoidtrading.automation;

public record TradeBatchPlan(int trades, int emeralds, int producedItems) {
    public static int limitByResources(int remaining, int[] costs, int[] available) {
        if (remaining < 0 || costs.length != available.length) throw new IllegalArgumentException("Invalid resource limits");
        int trades = remaining;
        for (int i = 0; i < costs.length; i++) {
            if (costs[i] <= 0 || available[i] < 0) throw new IllegalArgumentException("Invalid ingredient count");
            trades = Math.min(trades, available[i] / costs[i]);
        }
        return trades;
    }
    public static TradeBatchPlan toOfferLimit(int uses, int maxUses, int emeraldCost, int outputCount) {
        int trades = maxUses - uses;
        if (trades <= 0 || emeraldCost <= 0 || outputCount <= 0) {
            throw new IllegalArgumentException("Trade batch has no executable trades");
        }
        long emeralds = (long) trades * emeraldCost;
        long produced = (long) trades * outputCount;
        if (emeralds > Integer.MAX_VALUE || produced > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Trade batch exceeds integer inventory limits");
        }
        return new TradeBatchPlan(trades, (int) emeralds, (int) produced);
    }
}
