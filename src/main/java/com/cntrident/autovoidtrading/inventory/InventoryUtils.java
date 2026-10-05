package com.cntrident.autovoidtrading.inventory;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class InventoryUtils {
    public static final int PLAYER_SLOTS = 36;
    public static final int SHULKER_SLOTS = 27;

    private InventoryUtils() {
    }

    public record RequiredStack(ItemStack template, int requiredDirect, int minimumSourceStacks) {
    }

    public static InventorySnapshot emeraldSnapshot(Inventory inventory) {
        return emeraldSnapshot(inventory, null, -1);
    }

    public static InventorySnapshot emeraldSnapshot(Inventory inventory,
                                                     AbstractContainerMenu openBoxMenu,
                                                     int openBoxInventorySlot) {
        int direct = 0;
        int boxes = 0;
        for (int slot = 0; slot < PLAYER_SLOTS; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(Items.EMERALD)) {
                direct += stack.getCount();
            } else if (isUsableShulker(stack)) {
                if (slot == openBoxInventorySlot && openBoxMenu != null
                        && openBoxMenu.slots.size() >= SHULKER_SLOTS + PLAYER_SLOTS) {
                    for (int boxSlot = 0; boxSlot < SHULKER_SLOTS; boxSlot++) {
                        ItemStack current = openBoxMenu.getSlot(boxSlot).getItem();
                        if (current.is(Items.EMERALD)) boxes += current.getCount();
                    }
                } else {
                    boxes += storedItems(stack).stream().filter(item -> item.is(Items.EMERALD))
                            .mapToInt(ItemStack::getCount).sum();
                }
            }
        }
        return new InventorySnapshot(direct, boxes);
    }

    public static int countDirect(Inventory inventory, net.minecraft.world.item.Item item) {
        int result = 0;
        for (int slot = 0; slot < PLAYER_SLOTS; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(item)) result += stack.getCount();
        }
        return result;
    }

    public static int countDirectMatching(Inventory inventory, ItemStack template) {
        int result = 0;
        for (int slot = 0; slot < PLAYER_SLOTS; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (ItemStack.isSameItemSameComponents(stack, template)) result += stack.getCount();
        }
        return result;
    }

    public static List<Integer> directMatchingSlots(Inventory inventory, ItemStack template) {
        List<Integer> result = new ArrayList<>();
        for (int slot = 0; slot < PLAYER_SLOTS; slot++) {
            if (ItemStack.isSameItemSameComponents(inventory.getItem(slot), template)) result.add(slot);
        }
        return List.copyOf(result);
    }

    public static List<Integer> emeraldSourceBoxes(Inventory inventory) {
        List<Integer> result = new ArrayList<>();
        for (int slot = 0; slot < PLAYER_SLOTS; slot++) {
            ItemStack box = inventory.getItem(slot);
            if (isUsableShulker(box) && storedItems(box).stream().anyMatch(item -> item.is(Items.EMERALD))) {
                result.add(slot);
            }
        }
        return List.copyOf(result);
    }

    public static List<Integer> ingredientSourceBoxes(Inventory inventory,
                                                      List<RequiredStack> requirements) {
        List<Integer> result = new ArrayList<>();
        for (int slot = 0; slot < PLAYER_SLOTS; slot++) {
            ItemStack box = inventory.getItem(slot);
            if (!isUsableShulker(box)) continue;
            boolean containsRequired = storedItems(box).stream().anyMatch(stored -> requirements.stream()
                    .anyMatch(required -> ItemStack.isSameItemSameComponents(
                            stored, required.template())));
            if (containsRequired) result.add(slot);
        }
        return List.copyOf(result);
    }

    public static int countAllMatching(Inventory inventory, ItemStack template) {
        int result = countDirectMatching(inventory, template);
        for (int slot = 0; slot < PLAYER_SLOTS; slot++) {
            ItemStack box = inventory.getItem(slot);
            if (!isExpandableShulker(box)) continue;
            for (ItemStack stored : storedItems(box)) {
                if (ItemStack.isSameItemSameComponents(stored, template)) {
                    result += stored.getCount() * box.getCount();
                }
            }
        }
        return result;
    }

    public static List<Integer> destinationBoxes(Inventory inventory, net.minecraft.world.item.Item target) {
        List<BoxScore> scores = new ArrayList<>();
        for (int slot = 0; slot < PLAYER_SLOTS; slot++) {
            ItemStack box = inventory.getItem(slot);
            if (!isUsableShulker(box)) continue;
            List<ItemStack> contents = storedItems(box);
            boolean matchingSpace = contents.stream().anyMatch(stack -> stack.is(target)
                    && stack.getCount() < stack.getMaxStackSize());
            boolean empty = contents.stream().anyMatch(ItemStack::isEmpty);
            boolean emptyBox = contents.stream().allMatch(ItemStack::isEmpty);
            if (matchingSpace || empty) scores.add(new BoxScore(slot, emptyBox ? 0 : matchingSpace ? 1 : 2));
        }
        scores.sort(Comparator.comparingInt(BoxScore::priority).thenComparingInt(BoxScore::slot));
        return scores.stream().map(BoxScore::slot).toList();
    }

    public static boolean hasShulkerCapacity(Inventory inventory, ItemStack result) {
        return hasShulkerCapacity(inventory, result, result.getCount());
    }

    public static boolean hasShulkerCapacity(Inventory inventory, ItemStack result, int itemCount) {
        return shulkerCapacity(inventory, result) >= itemCount;
    }

    public static int shulkerCapacity(Inventory inventory, ItemStack result) {
        long capacity = 0;
        for (int boxSlot : destinationBoxes(inventory, result.getItem())) {
            for (ItemStack stack : storedItems(inventory.getItem(boxSlot))) {
                if (stack.isEmpty()) capacity += result.getMaxStackSize();
                else if (ItemStack.isSameItemSameComponents(stack, result)) {
                    capacity += result.getMaxStackSize() - stack.getCount();
                }
                if (capacity >= Integer.MAX_VALUE) return Integer.MAX_VALUE;
            }
        }
        return (int) capacity;
    }

    public static int emeraldStackCountInShulkers(Inventory inventory) {
        int count = 0;
        for (int slot = 0; slot < PLAYER_SLOTS; slot++) {
            ItemStack box = inventory.getItem(slot);
            if (!isUsableShulker(box)) continue;
            for (ItemStack stack : storedItems(box)) {
                if (stack.is(Items.EMERALD)) count++;
            }
        }
        return count;
    }

    public static boolean hasEmptyInventoryCapacity(Inventory inventory, ItemStack result, int itemCount) {
        return hasTradeStagingCapacity(inventory, result, itemCount, 0);
    }

    public static boolean hasTradeStagingCapacity(Inventory inventory, ItemStack result,
                                                  int itemCount, int requiredDirectEmeralds) {
        return hasTradeStagingCapacity(inventory, result, itemCount, requiredDirectEmeralds, 0);
    }

    public static boolean hasTradeStagingCapacity(Inventory inventory, ItemStack result,
                                                  int itemCount, int requiredDirectEmeralds,
                                                  int minimumEmeraldStacksToWithdraw) {
        return hasTradeStagingCapacity(inventory, result, itemCount, List.of(new RequiredStack(
                Items.EMERALD.getDefaultInstance(), requiredDirectEmeralds,
                minimumEmeraldStacksToWithdraw)));
    }

    public static boolean hasTradeStagingCapacity(Inventory inventory, ItemStack result,
                                                  int itemCount, List<RequiredStack> requirements) {
        int emptySlots = 0;
        for (int slot = 0; slot < PLAYER_SLOTS; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty()) emptySlots++;
        }
        int resultSlots = (itemCount + result.getMaxStackSize() - 1) / result.getMaxStackSize();
        int ingredientSlots = 0;
        for (RequiredStack requirement : requirements) {
            int stackSize = requirement.template().getMaxStackSize();
            int current = countDirectMatching(inventory, requirement.template());
            int deficit = Math.max(0, requirement.requiredDirect() - current);
            int stacksForCost = (deficit + stackSize - 1) / stackSize;
            int sourceStacks = Math.max(stacksForCost, Math.max(0, requirement.minimumSourceStacks()));
            int mergeCapacity = 0;
            for (int slot = 0; slot < PLAYER_SLOTS; slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (ItemStack.isSameItemSameComponents(stack, requirement.template())) {
                    mergeCapacity += stack.getMaxStackSize() - stack.getCount();
                }
            }
            int incoming = sourceStacks * stackSize;
            ingredientSlots += (Math.max(0, incoming - mergeCapacity) + stackSize - 1) / stackSize;
        }
        return emptySlots >= resultSlots + ingredientSlots;
    }

    public static int generatedResultDestination(Inventory inventory, ItemStack result,
                                                 List<Integer> generatedSlots) {
        for (int slot : generatedSlots) {
            ItemStack existing = inventory.getItem(slot);
            if (ItemStack.isSameItemSameComponents(existing, result)
                    && existing.getCount() + result.getCount() <= existing.getMaxStackSize()) {
                return slot;
            }
        }
        return firstEmptyInventorySlot(inventory);
    }

    public static int firstEmptyInventorySlot(Inventory inventory) {
        for (int slot = 0; slot < PLAYER_SLOTS; slot++) {
            if (inventory.getItem(slot).isEmpty()) return slot;
        }
        return -1;
    }

    public static boolean isUsableShulker(ItemStack stack) {
        return stack.getCount() == 1 && isExpandableShulker(stack);
    }
    public static boolean isExpandableShulker(ItemStack stack) {
        return stack.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock() instanceof ShulkerBoxBlock
                && stack.get(DataComponents.CONTAINER_LOOT) == null
                && stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).allItemsCopyStream().count() <= SHULKER_SLOTS;
    }
    public static int firstStackedShulker(Inventory inventory) {
        for (int slot = 0; slot < PLAYER_SLOTS; slot++) {
            var stack = inventory.getItem(slot);
            if (stack.getCount() > 1 && isExpandableShulker(stack)) return slot;
        }
        return -1;
    }
    /** Only request a new source box after available single boxes cannot cover the need. */
    public static int stackedIngredientBox(Inventory inventory, List<RequiredStack> needs) {
        for (var need : needs) {
            int available = countDirectMatching(inventory, need.template());
            for (int i = 0; i < PLAYER_SLOTS; i++) {
                var box = inventory.getItem(i);
                if (isUsableShulker(box)) for (var stored : storedItems(box))
                    if (ItemStack.isSameItemSameComponents(stored, need.template())) available += stored.getCount();
            }
            if (available >= need.requiredDirect() || available > countDirectMatching(inventory, need.template())) continue;
            for (int i = 0; i < PLAYER_SLOTS; i++) {
                var box = inventory.getItem(i);
                if (box.getCount() > 1 && isExpandableShulker(box) && storedItems(box).stream()
                        .anyMatch(s -> !s.isEmpty() && ItemStack.isSameItemSameComponents(s, need.template()))) return i;
            }
        }
        return -1;
    }
    public static int stackedOutputBox(Inventory inventory, ItemStack output) {
        if (output.isEmpty()) return -1;
        for (int i = 0; i < PLAYER_SLOTS; i++) {
            var box = inventory.getItem(i);
            if (isUsableShulker(box) && storedItems(box).stream().allMatch(ItemStack::isEmpty)) return -1;
        }
        for (int i = 0; i < PLAYER_SLOTS; i++) {
            var box = inventory.getItem(i);
            if (box.getCount() > 1 && isExpandableShulker(box)
                    && storedItems(box).stream().allMatch(ItemStack::isEmpty)) return i;
        }
        if (shulkerCapacity(inventory, output) > 0) return -1;
        for (int i = 0; i < PLAYER_SLOTS; i++) {
            var box = inventory.getItem(i);
            if (box.getCount() > 1 && isExpandableShulker(box) && storedItems(box).stream().anyMatch(s ->
                    s.isEmpty() || ItemStack.isSameItemSameComponents(s, output) && s.getCount() < s.getMaxStackSize())) return i;
        }
        return -1;
    }

    public static NonNullList<ItemStack> storedItems(ItemStack stack) {
        NonNullList<ItemStack> result = NonNullList.withSize(SHULKER_SLOTS, ItemStack.EMPTY);
        stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(result);
        return result;
    }

    private record BoxScore(int slot, int priority) {
    }
}
