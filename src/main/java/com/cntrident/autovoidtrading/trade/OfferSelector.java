package com.cntrident.autovoidtrading.trade;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.Comparator;
import java.util.Optional;

public final class OfferSelector {
    private OfferSelector() {
    }

    public record Selection(int index, MerchantOffer offer, int emeraldCost) {
    }
    public record Quote(int index, ItemStack first, ItemStack second, ItemStack output) {
        public static Quote capture(Selection selection) {
            var offer = selection.offer();
            return new Quote(selection.index(), offer.getCostA().copy(), offer.getCostB().copy(), offer.getResult().copy());
        }
        public boolean matches(Selection selection) {
            var offer = selection.offer();
            return index == selection.index() && ItemStack.matches(first, offer.getCostA())
                    && ItemStack.matches(second, offer.getCostB()) && ItemStack.matches(output, offer.getResult());
        }
    }

    public record Score(int totalCost, int outputCount, int index) implements Comparable<Score> {
        @Override
        public int compareTo(Score other) {
            long left = (long) totalCost * Math.max(1, other.outputCount);
            long right = (long) other.totalCost * Math.max(1, outputCount);
            int perItem = Long.compare(left, right);
            if (perItem != 0) return perItem;
            int total = Integer.compare(totalCost, other.totalCost);
            return total != 0 ? total : Integer.compare(index, other.index);
        }
    }

    public static Optional<Selection> select(MerchantOffers offers, Item target, Identifier enchantmentId) {
        return java.util.stream.IntStream.range(0, offers.size())
                .mapToObj(index -> selectionAt(index, offers.get(index), target, enchantmentId))
                .flatMap(Optional::stream)
                .min(Comparator.comparing(selection -> new Score(selection.emeraldCost(),
                        selection.offer().getResult().getCount(), selection.index())));
    }

    public static Optional<Selection> selectionAt(int index, MerchantOffer offer, Item target,
                                                   Identifier enchantmentId) {
        if (offer.isOutOfStock() || !offer.getResult().is(target)) return Optional.empty();
        if (target == Items.ENCHANTED_BOOK && enchantmentId != null
                && !hasStoredEnchantment(offer.getResult(), enchantmentId)) {
            return Optional.empty();
        }
        ItemStack a = offer.getCostA();
        ItemStack b = offer.getCostB();
        int emeralds = supportedInputEmeraldCost(a, b);
        if (emeralds < 0) return Optional.empty();
        return Optional.of(new Selection(index, offer, emeralds));
    }

    static int supportedInputEmeraldCost(ItemStack a, ItemStack b) {
        return supportedInputEmeraldCost(a.getCount(), !a.isEmpty() && a.is(Items.EMERALD),
                b.getCount(), b.is(Items.EMERALD));
    }

    static int supportedInputEmeraldCost(int firstCount, boolean firstIsEmerald,
                                         int secondCount, boolean secondIsEmerald) {
        if (!firstIsEmerald) return -1;
        return firstCount + (secondIsEmerald ? secondCount : 0);
    }

    private static boolean hasStoredEnchantment(ItemStack stack, Identifier target) {
        ItemEnchantments enchantments = stack.get(DataComponents.STORED_ENCHANTMENTS);
        if (enchantments == null || enchantments.isEmpty()) return false;
        for (Holder<Enchantment> holder : enchantments.keySet()) {
            Identifier id = holder.unwrapKey().map(key -> key.identifier()).orElse(null);
            if (target.equals(id)) return true;
        }
        return false;
    }

}
