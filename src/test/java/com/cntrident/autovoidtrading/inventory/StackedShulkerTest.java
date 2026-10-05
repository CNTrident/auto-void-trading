package com.cntrident.autovoidtrading.inventory;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class StackedShulkerTest {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        Items.SHULKER_BOX.builtInRegistryHolder().bindComponents(DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 64).build());
        Items.BOOK.builtInRegistryHolder().bindComponents(DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 64).build());
    }
    @Test void filledStacksAreDetectedAndIndividualCopyPreservesContentsAndName() {
        var stack = new ItemStack(Items.SHULKER_BOX, 3);
        stack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.BOOK, 2))));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("boxes"));
        assertTrue(InventoryUtils.isExpandableShulker(stack)); assertFalse(InventoryUtils.isUsableShulker(stack));
        var single = stack.copyWithCount(1);
        assertTrue(InventoryUtils.isUsableShulker(single));
        assertEquals(2, InventoryUtils.storedItems(single).getFirst().getCount());
        assertEquals("boxes", single.get(DataComponents.CUSTOM_NAME).getString());
        assertEquals(3, stack.getCount());
    }
    @Test void oversizedContainersCannotBeTruncatedByExpansion() {
        var contents = NonNullList.withSize(28, ItemStack.EMPTY); contents.set(27, new ItemStack(Items.BOOK));
        var stack = new ItemStack(Items.SHULKER_BOX, 2);
        stack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents));
        assertFalse(InventoryUtils.isExpandableShulker(stack));
        assertEquals(1, stack.get(DataComponents.CONTAINER).nonEmptyItemCopyStream().count());
    }
    @Test void outputUsesAnExistingSingleBeforeRequestingAnotherFromTheStack() {
        var inventory = new net.minecraft.world.entity.player.Inventory(null, new net.minecraft.world.entity.EntityEquipment());
        inventory.setItem(0, new ItemStack(Items.SHULKER_BOX, 64));
        assertEquals(0, InventoryUtils.stackedOutputBox(inventory, new ItemStack(Items.BOOK)));
        inventory.setItem(1, new ItemStack(Items.SHULKER_BOX));
        assertEquals(-1, InventoryUtils.stackedOutputBox(inventory, new ItemStack(Items.BOOK)));
        inventory.getItem(1).set(DataComponents.CONTAINER, ItemContainerContents.fromItems(
                java.util.Collections.nCopies(27, new ItemStack(Items.BOOK, 64))));
        assertEquals(0, InventoryUtils.stackedOutputBox(inventory, new ItemStack(Items.BOOK)));
        assertEquals(64, inventory.getItem(0).getCount());
    }
    @Test void materialExpansionWaitsUntilTheAvailableSingleBoxIsConsumed() {
        var inventory = new net.minecraft.world.entity.player.Inventory(null, new net.minecraft.world.entity.EntityEquipment());
        var books = new ItemStack(Items.SHULKER_BOX, 64);
        books.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.BOOK, 2))));
        inventory.setItem(0, new ItemStack(Items.SHULKER_BOX, 64)); inventory.setItem(1, books);
        var requirements = List.of(new InventoryUtils.RequiredStack(new ItemStack(Items.BOOK), 8, 0));
        assertEquals(1, InventoryUtils.stackedIngredientBox(inventory, requirements));
        inventory.setItem(2, books.copyWithCount(1));
        assertEquals(-1, InventoryUtils.stackedIngredientBox(inventory, requirements));
        assertEquals(130, InventoryUtils.countAllMatching(inventory, new ItemStack(Items.BOOK)));
        inventory.getItem(2).set(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        assertEquals(1, InventoryUtils.stackedIngredientBox(inventory, requirements));
    }
    @Test void emptyBoxesPrecedeFilledBoxesAndEmptyStacksCanBeUsedFirst() {
        var inventory = new net.minecraft.world.entity.player.Inventory(null, new net.minecraft.world.entity.EntityEquipment());
        var filled = new ItemStack(Items.SHULKER_BOX);
        filled.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.BOOK, 2))));
        inventory.setItem(0, filled); inventory.setItem(5, new ItemStack(Items.SHULKER_BOX));
        assertEquals(List.of(5, 0), InventoryUtils.destinationBoxes(inventory, Items.BOOK));
        inventory.setItem(5, new ItemStack(Items.SHULKER_BOX, 64));
        assertEquals(5, InventoryUtils.stackedOutputBox(inventory, new ItemStack(Items.BOOK)));
    }
}
