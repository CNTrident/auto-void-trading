package com.cntrident.autovoidtrading.trade;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;

class OfferSelectorTest {
    private static final Identifier MENDING = Identifier.parse("minecraft:mending");
    private static final Holder<Enchantment> MENDING_HOLDER = Holder.Reference.createStandAlone(
            new HolderOwner<>() {}, ResourceKey.create(Registries.ENCHANTMENT, MENDING));
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        for (var item : java.util.List.of(Items.EMERALD, Items.BOOK, Items.ENCHANTED_BOOK))
            item.builtInRegistryHolder().bindComponents(DataComponentMap.builder()
                    .set(DataComponents.MAX_STACK_SIZE, item == Items.ENCHANTED_BOOK ? 1 : 64).build());
    }
    private static MerchantOffer offer(int price) {
        var enchantments = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        enchantments.set(MENDING_HOLDER, 1);
        var book = new ItemStack(Items.ENCHANTED_BOOK);
        book.set(DataComponents.STORED_ENCHANTMENTS, enchantments.toImmutable());
        return new MerchantOffer(new ItemCost(Items.EMERALD, price), Optional.of(new ItemCost(Items.BOOK)), book, 12, 0, 0);
    }
    @Test void identicalEnchantedBooksUseTheCheapestActualPriceAndCanBeReselected() {
        var offers = new MerchantOffers(); offers.add(offer(30)); offers.add(offer(18)); offers.add(offer(24));
        assertEquals(1, OfferSelector.select(offers, Items.ENCHANTED_BOOK, MENDING).orElseThrow().index());
        offers.get(2).addToSpecialPriceDiff(-20);
        var cheaper = OfferSelector.select(offers, Items.ENCHANTED_BOOK, MENDING).orElseThrow();
        assertEquals(2, cheaper.index()); assertEquals(4, cheaper.emeraldCost());
        offers.get(2).setToOutOfStock();
        assertEquals(1, OfferSelector.select(offers, Items.ENCHANTED_BOOK, MENDING).orElseThrow().index());
    }
    @Test void snapshotChecksComponentsAndKeepsACopyOfPrices() {
        var selection = new OfferSelector.Selection(0, offer(18), 18);
        var snapshot = OfferSelector.Quote.capture(selection);
        assertTrue(snapshot.matches(selection));
        selection.offer().getResult().set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("changed"));
        assertFalse(snapshot.matches(selection));
        var priced = new OfferSelector.Selection(0, offer(18), 18);
        snapshot = OfferSelector.Quote.capture(priced);
        priced.offer().addToSpecialPriceDiff(-1);
        assertFalse(snapshot.matches(priced));
    }
}
