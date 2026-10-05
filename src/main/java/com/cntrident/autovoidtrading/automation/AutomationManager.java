package com.cntrident.autovoidtrading.automation;

import com.cntrident.autovoidtrading.AutoVoidTradingClient;
import com.cntrident.autovoidtrading.compat.ItemScrollerTradeBridge;
import com.cntrident.autovoidtrading.compat.QuickShulkerBridge;
import com.cntrident.autovoidtrading.config.ClientConfig;
import com.cntrident.autovoidtrading.gui.ConfigScreen;
import com.cntrident.autovoidtrading.inventory.InventoryUtils;
import com.cntrident.autovoidtrading.inventory.InventorySnapshot;
import com.cntrident.autovoidtrading.network.NetworkTracker;
import com.cntrident.autovoidtrading.trade.OfferSelector;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class AutomationManager {
    public static final AutomationManager INSTANCE = new AutomationManager();

    private record IngredientNeed(ItemStack template, int required) {
    }

    public enum State {
        IDLE,
        EXPAND_STACKED_BOXES,
        WAIT_SPLIT_PICK,
        WAIT_SPLIT_ONE,
        WAIT_SPLIT_RETURN,
        SEEK_VILLAGER,
        WAIT_MERCHANT,
        READ_OFFERS,
        WAIT_CLOSE_FOR_WITHDRAW,
        OPEN_EMERALD_BOX,
        WAIT_EMERALD_BOX,
        WITHDRAW_EMERALD,
        WAIT_EMERALD_CLICK,
        CLOSE_EMERALD_BOX,
        REOPEN_BOUND_VILLAGER,
        WAIT_REOPENED_MERCHANT,
        WAIT_GATEWAY,
        GATEWAY_DELAY,
        SELECT_TRADE,
        WAIT_RESULT,
        PICK_RESULT,
        WAIT_RESULT_PICK,
        PLACE_RESULT,
        WAIT_RESULT_PLACE,
        WAIT_MERCHANT_CLOSE,
        OPEN_OUTPUT_BOX,
        WAIT_OUTPUT_BOX,
        DEPOSIT_OUTPUT,
        WAIT_OUTPUT_CLICK,
        CLOSE_OUTPUT_BOX,
        WAIT_BOX_CLOSE,
        SIGNAL_TRAPPED_CHEST,
        WAIT_TRAPPED_CHEST_TARGET,
        WAIT_TRAPPED_CHEST,
        CLOSE_TRAPPED_CHEST,
        WAIT_TRAPPED_CHEST_CLOSE,
        WAIT_POST_CHEST_GATEWAY,
        WAIT_NEXT_ROUND,
        STOPPING
    }

    private State state = State.IDLE;
    private int age;
    private int deadline;
    private final CycleProgress progress = new CycleProgress();
    private final TickCountdown gatewayCountdown = new TickCountdown();
    private Item targetItem;
    private Identifier targetEnchantmentId;
    private UUID boundVillagerUuid;
    private OfferSelector.Selection selected;
    private OfferSelector.Quote offerQuote;
    private final ReturnGate returnGate = new ReturnGate();
    private boolean outboundTeleportSeen;
    private int emeraldCost;
    private int plannedTrades;
    private int plannedOutputItems;
    private int completedTrades;
    private boolean materialsExhausted;
    private int emeraldStacksToWithdrawForSpace;
    private int emeraldStacksWithdrawnForSpace;
    private List<IngredientNeed> ingredientNeeds = List.of();
    private int itemScrollerUsesBefore;
    private boolean revalidating;
    private ItemStack selectedResultTemplate = ItemStack.EMPTY;
    private MerchantScreen merchantScreen;

    private List<Integer> boxSlots = List.of();
    private int boxIndex;
    private int activeBoxInventorySlot = -1;
    // Keep filling this destination across menu closes and trading rounds.
    private int preferredOutputBoxSlot = -1;
    private int resultInventorySlot = -1;
    private int resultSlotCountBefore;
    private int resultPlacementCount;
    private final List<Integer> resultInventorySlots = new ArrayList<>();

    private long waitRevision;
    private int waitContainerId;
    private int waitStateId;
    private int clickSentAt;
    private long positionRevisionBaseline;
    private int gatewayArmedUntil = Integer.MIN_VALUE;
    private int chestOpenedAt;
    private int trappedChestAttempts;
    private int trappedChestRecoveryAttempts;
    private boolean trappedChestHoldOpenMode;
    private int holdOpenWaitFailures;
    private boolean holdOpenJumpUsed;
    private int trappedChestSearchDeadline;
    private int postChestGatewayDeadline;
    private State postChestGatewayFallbackState = State.SIGNAL_TRAPPED_CHEST;
    private long postChestPositionRevisionBaseline;
    private long trappedChestOpenScreenBaseline;
    private BlockPos trappedChestOpenPlayerPos;
    private int returnPositionCheckAt;
    private double trapVerticalBaselineY = Double.NaN;
    private boolean verticalLagWarned;
    private int nextMerchantRetryAt;
    private State afterBoxCloseState;
    private State afterOutputStorageState = State.SIGNAL_TRAPPED_CHEST;
    private long boxCloseRevision;
    private int boxClosedAt;
    private boolean stopRequested;
    private State afterExpansionState = State.SEEK_VILLAGER;
    private int splitSource, splitDestination;
    private ItemStack splitTemplate = ItemStack.EMPTY;
    private boolean stackedBoxNoticeSent;
    private String status = "空闲";

    private AutomationManager() {
    }

    public boolean isRunning() {
        return state != State.IDLE;
    }

    public boolean shouldBlockAttack() {
        return switch (state) {
            case EXPAND_STACKED_BOXES, WAIT_SPLIT_PICK, WAIT_SPLIT_ONE, WAIT_SPLIT_RETURN -> true;
            case WAIT_MERCHANT, READ_OFFERS, WAIT_CLOSE_FOR_WITHDRAW,
                 OPEN_EMERALD_BOX, WAIT_EMERALD_BOX, WITHDRAW_EMERALD,
                 WAIT_EMERALD_CLICK, CLOSE_EMERALD_BOX, REOPEN_BOUND_VILLAGER,
                 WAIT_REOPENED_MERCHANT, WAIT_GATEWAY, GATEWAY_DELAY,
                 SELECT_TRADE, WAIT_RESULT, PICK_RESULT, WAIT_RESULT_PICK,
                 PLACE_RESULT, WAIT_RESULT_PLACE, WAIT_MERCHANT_CLOSE -> true;
            default -> false;
        };
    }

    public String statusText() {
        return status;
    }

    public String progressText() {
        return "轮次 " + progress.current() + "/" + progress.requested();
    }

    public InventorySnapshot emeraldSnapshot(LocalPlayer player) {
        return InventoryUtils.emeraldSnapshot(player.getInventory(), player.containerMenu,
                activeBoxInventorySlot);
    }

    public void toggle(Minecraft client) {
        if (isRunning()) {
            stopRequested = true;
            status = "正在安全停止";
        } else {
            start(client);
        }
    }

    private void start(Minecraft client) {
        if (client.player == null || client.level == null) return;
        ClientConfig config = ClientConfig.get();
        if (!ConfigScreen.validItemId(config.targetItemId)) {
            error(client, "目标物品 ID 无效：" + config.targetItemId);
            return;
        }
        if (!QuickShulkerBridge.available()) {
            error(client, "Quick Shulker API 不可用");
            return;
        }
        if (client.player.containerMenu != client.player.inventoryMenu
                || !client.player.inventoryMenu.getCarried().isEmpty()) {
            error(client, "请先关闭当前容器并清空鼠标光标上的物品");
            return;
        }
        Identifier id = Identifier.parse(config.targetItemId);
        targetItem = BuiltInRegistries.ITEM.getValue(id);
        targetEnchantmentId = null;
        if (targetItem == Items.ENCHANTED_BOOK) {
            Identifier enchantmentId = Identifier.tryParse(config.enchantmentId);
            if (enchantmentId == null || !client.level.registryAccess()
                    .lookupOrThrow(Registries.ENCHANTMENT).containsKey(enchantmentId)) {
                error(client, "附魔类型 ID 无效：" + config.enchantmentId);
                return;
            }
            targetEnchantmentId = enchantmentId;
        }
        preferredOutputBoxSlot = -1;
        progress.start(config.cycleCount);
        age = 0;
        stopRequested = false;
        clearRound();
        afterExpansionState = State.SEEK_VILLAGER;
        state = State.EXPAND_STACKED_BOXES;
        status = "等待最近的村民";
        client.player.sendSystemMessage(Component.translatable(
                "message.auto_void_trading.started", progress.requested()));
    }

    public void tick(Minecraft client) {
        if (!isRunning()) return;
        age++;
        LocalPlayer player = client.player;
        if (player == null || client.level == null || !player.isAlive()) {
            forceStop(client, "玩家或世界不可用");
            return;
        }
        if (stopRequested || state == State.STOPPING) {
            safeStop(client, false, null);
            return;
        }

        // Collapse all purely local state transitions into this client tick. A state which still
        // needs a packet or a later tick simply remains unchanged and ends the loop.
        for (int transition = 0; transition < 32 && isRunning(); transition++) {
            State before = state;
            switch (state) {
                case EXPAND_STACKED_BOXES -> expandStackedBoxes(client);
                case WAIT_SPLIT_PICK -> waitSplitPickup(client);
                case WAIT_SPLIT_ONE -> waitSplitOne(client);
                case WAIT_SPLIT_RETURN -> waitSplitReturn(client);
                case SEEK_VILLAGER -> seekVillager(client);
                case WAIT_MERCHANT -> waitMerchant(client, false);
                case READ_OFFERS -> readOffers(client, false);
                case WAIT_CLOSE_FOR_WITHDRAW -> waitInventoryMenu(client, State.OPEN_EMERALD_BOX);
                case OPEN_EMERALD_BOX -> openNextEmeraldBox(client);
                case WAIT_EMERALD_BOX -> waitForBox(client, State.WITHDRAW_EMERALD);
                case WITHDRAW_EMERALD -> withdrawEmerald(client);
                case WAIT_EMERALD_CLICK -> waitEmeraldClick(client);
                case CLOSE_EMERALD_BOX -> closeBox(client, State.REOPEN_BOUND_VILLAGER);
                case REOPEN_BOUND_VILLAGER -> reopenBoundVillager(client);
                case WAIT_REOPENED_MERCHANT -> waitMerchant(client, true);
                case WAIT_GATEWAY -> waitGateway(client);
                case GATEWAY_DELAY -> tickGatewayDelay();
                case SELECT_TRADE -> selectTrade(client);
                case WAIT_RESULT -> waitResult(client);
                case PICK_RESULT -> pickResult(client);
                case WAIT_RESULT_PICK -> waitResultPick(client);
                case PLACE_RESULT -> placeResult(client);
                case WAIT_RESULT_PLACE -> waitResultPlace(client);
                case WAIT_MERCHANT_CLOSE -> waitInventoryMenu(client, State.OPEN_OUTPUT_BOX);
                case OPEN_OUTPUT_BOX -> openNextOutputBox(client);
                case WAIT_OUTPUT_BOX -> waitForBox(client, State.DEPOSIT_OUTPUT);
                case DEPOSIT_OUTPUT -> depositOutput(client);
                case WAIT_OUTPUT_CLICK -> waitOutputClick(client);
                case CLOSE_OUTPUT_BOX -> closeBox(client, State.SIGNAL_TRAPPED_CHEST);
                case WAIT_BOX_CLOSE -> waitBoxClose(client);
                case SIGNAL_TRAPPED_CHEST -> signalTrappedChest(client);
                case WAIT_TRAPPED_CHEST_TARGET -> waitTrappedChestTarget(client);
                case WAIT_TRAPPED_CHEST -> waitTrappedChest(client);
                case CLOSE_TRAPPED_CHEST -> closeTrappedChest(client);
                case WAIT_TRAPPED_CHEST_CLOSE -> waitTrappedChestClose(client);
                case WAIT_POST_CHEST_GATEWAY -> waitPostChestGateway(client);
                case WAIT_NEXT_ROUND -> waitNextRound(client);
                default -> {
                }
            }
            if (state == before || (before != State.GATEWAY_DELAY && state == State.GATEWAY_DELAY)) break;
        }
    }

    private void seekVillager(Minecraft client) {
        // Do not interact through a container the player opened manually. Its screen must remain
        // visible so vanilla can close it normally instead of creating a server-side ghost viewer.
        if (client.player.containerMenu != client.player.inventoryMenu) return;
        Villager villager = null;
        double nearestDistance = Double.MAX_VALUE;
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof Villager candidate) || candidate.isBaby()) continue;
            double distance = candidate.distanceToSqr(client.player);
            double searchDistance = ClientConfig.get().villagerSearchDistance;
            if (distance <= searchDistance * searchDistance
                    && distance < nearestDistance && visibleEntity(client, candidate)) {
                villager = candidate;
                nearestDistance = distance;
            }
        }
        if (villager == null) return;
        boundVillagerUuid = villager.getUUID();
        if (!interactVillager(client, villager)) {
            fail(client, "无法与最近的村民交互");
            return;
        }
        deadline = age + ClientConfig.get().menuTimeoutTicks;
        nextMerchantRetryAt = age + ClientConfig.get().merchantRetryTicks;
        state = State.WAIT_MERCHANT;
        status = "读取村民交易";
    }

    private void waitMerchant(Minecraft client, boolean reopened) {
        if (client.player.containerMenu instanceof MerchantMenu menu && !menu.getOffers().isEmpty()) {
            revalidating = reopened;
            state = State.READ_OFFERS;
            return;
        }
        if (age >= nextMerchantRetryAt && client.player.containerMenu == client.player.inventoryMenu) {
            Entity entity = findBoundEntity(client);
            if (entity instanceof Villager villager && interactVillager(client, villager)) {
                nextMerchantRetryAt = age + ClientConfig.get().merchantRetryTicks;
                status = reopened ? "重新尝试打开绑定村民交易" : "重新朝向并读取绑定村民交易";
            }
        }
        if (age >= deadline) fail(client, "等待村民交易菜单超时");
    }

    private void readOffers(Minecraft client, boolean ignored) {
        if (!(client.player.containerMenu instanceof MerchantMenu menu)) {
            fail(client, "村民交易菜单意外关闭");
            return;
        }
        Optional<OfferSelector.Selection> match = OfferSelector.select(
                menu.getOffers(), targetItem, targetEnchantmentId);
        if (match.isEmpty()) {
            fail(client, targetItem == Items.ENCHANTED_BOOK
                    ? "绑定村民没有指定附魔类型的可用附魔书交易"
                    : "绑定村民没有可用的目标交易");
            return;
        }
        OfferSelector.Selection current = match.get();
        if (revalidating && (offerQuote == null || !offerQuote.matches(current))) {
            // This menu is still loaded: safely plan again using the cheapest current quote.
            revalidating = false;
            warnStrategy(client, "重新打开菜单后报价变化，已重新选择当前最便宜的匹配报价并计算原料。 ");
        }
        selected = current;
        emeraldCost = current.emeraldCost();
        selectedResultTemplate = current.offer().getResult().copy();
        offerQuote = OfferSelector.Quote.capture(current);
        TradeBatchPlan batch;
        try {
            int remaining = current.offer().getMaxUses() - current.offer().getUses();
            int affordable = affordableTrades(client.player, current.offer().getCostA(), current.offer().getCostB(), remaining, true);
            materialsExhausted = affordable < remaining;
            if (affordable == 0) {
                endForMaterials(client); return;
            }
            batch = TradeBatchPlan.toOfferLimit(0, affordable,
                    emeraldCost, current.offer().getResult().getCount());
        } catch (IllegalArgumentException exception) {
            fail(client, "目标报价的交易数量超出安全范围");
            return;
        }
        plannedTrades = batch.trades();
        plannedOutputItems = batch.producedItems();
        try {
            ingredientNeeds = ingredientNeeds(current.offer().getCostA(), current.offer().getCostB(), plannedTrades);
        } catch (IllegalArgumentException exception) {
            fail(client, "目标报价的原料数量超出安全范围");
            return;
        }
        if (!revalidating) {
            emeraldStacksWithdrawnForSpace = 0;
            int initialShulkerCapacity = InventoryUtils.shulkerCapacity(
                    client.player.getInventory(), selectedResultTemplate);
            int existingTargetItems = InventoryUtils.countDirectMatching(
                    client.player.getInventory(), selectedResultTemplate);
            int shulkerShortfall = Math.max(0, plannedOutputItems - initialShulkerCapacity);
            int resultStackSize = selectedResultTemplate.getMaxStackSize();
            int slotsToFree = (shulkerShortfall + resultStackSize - 1) / resultStackSize;
            emeraldStacksToWithdrawForSpace = Math.min(slotsToFree,
                    InventoryUtils.emeraldStackCountInShulkers(client.player.getInventory()));
            List<InventoryUtils.RequiredStack> stagingRequirements = ingredientNeeds.stream()
                    .map(need -> new InventoryUtils.RequiredStack(need.template(), need.required(),
                            need.template().is(Items.EMERALD) ? emeraldStacksToWithdrawForSpace : 0))
                    .toList();
            if (!InventoryUtils.hasTradeStagingCapacity(client.player.getInventory(),
                    current.offer().getResult(), plannedOutputItems, stagingRequirements)) {
                fail(client, "玩家背包空槽不足，无法安全接收达到交易上限的全部产物");
                return;
            }
            for (IngredientNeed need : ingredientNeeds) {
                int total = InventoryUtils.countAllMatching(client.player.getInventory(), need.template());
                if (total < need.required()) {
                    fail(client, need.template().getHoverName().getString() + "不足以交易到本次上限，需要 "
                            + need.required() + "，当前共有 " + total);
                    return;
                }
            }
            if (existingTargetItems > 0) {
                resultInventorySlots.clear();
                resultInventorySlots.addAll(InventoryUtils.directMatchingSlots(
                        client.player.getInventory(), selectedResultTemplate));
                boxSlots = InventoryUtils.destinationBoxes(client.player.getInventory(), targetItem);
                boxIndex = 0;
                afterOutputStorageState = State.REOPEN_BOUND_VILLAGER;
                client.player.closeContainer();
                deadline = age + ClientConfig.get().menuTimeoutTicks;
                state = State.WAIT_MERCHANT_CLOSE;
                status = "交易前自动清理背包中的已有目标物品";
                warnStrategy(client, "检测到背包中有上次交易所得的同组件目标物品：先自动存入潜影盒，再重新验证村民报价。 ");
                return;
            }
        }
        if (!ingredientWithdrawalSatisfied(client.player)) {
            if (revalidating) {
                IngredientNeed missing = firstMissingIngredient(client.player);
                if (missing != null) {
                    fail(client, "从潜影盒取出后，背包中的 "
                            + missing.template().getHoverName().getString() + " 仍不足以交易到本次上限");
                    return;
                }
                prepareGatewayWait();
                return;
            }
            boxSlots = InventoryUtils.ingredientSourceBoxes(client.player.getInventory(),
                    ingredientNeeds.stream().map(need -> new InventoryUtils.RequiredStack(
                            need.template(), need.required(), need.template().is(Items.EMERALD)
                            ? emeraldStacksToWithdrawForSpace : 0)).toList());
            boxIndex = 0;
            client.player.closeContainer();
            deadline = age + ClientConfig.get().menuTimeoutTicks;
            state = State.WAIT_CLOSE_FOR_WITHDRAW;
            status = "从潜影盒取出交易原料";
            return;
        }
        prepareGatewayWait();
    }

    private void openNextEmeraldBox(Minecraft client) {
        if (ingredientWithdrawalSatisfied(client.player)) {
            state = State.REOPEN_BOUND_VILLAGER;
            return;
        }
        while (boxIndex < boxSlots.size()) {
            int inventorySlot = boxSlots.get(boxIndex++);
            if (openBox(client, inventorySlot, State.WAIT_EMERALD_BOX)) return;
        }
        if (canExpand(client, State.OPEN_EMERALD_BOX)) return;
        if (firstMissingIngredient(client.player) == null) {
            state = State.REOPEN_BOUND_VILLAGER;
        } else {
            IngredientNeed missing = firstMissingIngredient(client.player);
            fail(client, "无法从潜影盒取出足够的 "
                    + missing.template().getHoverName().getString());
        }
    }

    private void withdrawEmerald(Minecraft client) {
        AbstractContainerMenu menu = client.player.containerMenu;
        for (IngredientNeed need : ingredientNeeds) {
            boolean needsCost = InventoryUtils.countDirectMatching(
                    client.player.getInventory(), need.template()) < need.required();
            boolean needsSpace = need.template().is(Items.EMERALD)
                    && emeraldStacksWithdrawnForSpace < emeraldStacksToWithdrawForSpace;
            if (!needsCost && !needsSpace) continue;
            for (int slot = 0; slot < Math.min(InventoryUtils.SHULKER_SLOTS, menu.slots.size()); slot++) {
                ItemStack stored = menu.getSlot(slot).getItem();
                if (ItemStack.isSameItemSameComponents(stored, need.template())) {
                    if (need.template().is(Items.EMERALD)
                            && emeraldStacksWithdrawnForSpace < emeraldStacksToWithdrawForSpace) {
                        emeraldStacksWithdrawnForSpace++;
                    }
                    sendInput(client, menu, slot, 0,
                            ContainerInput.QUICK_MOVE, State.WAIT_EMERALD_CLICK);
                    return;
                }
            }
        }
        closeBox(client, State.OPEN_EMERALD_BOX);
    }

    private void waitEmeraldClick(Minecraft client) {
        if (clickSettled(client)) {
            if (ingredientWithdrawalSatisfied(client.player)) {
                closeBox(client, State.REOPEN_BOUND_VILLAGER);
            } else {
                state = State.WITHDRAW_EMERALD;
            }
        } else if (age >= deadline) fail(client, "取出交易原料时等待同步超时");
    }

    private boolean ingredientWithdrawalSatisfied(LocalPlayer player) {
        return firstMissingIngredient(player) == null
                && emeraldStacksWithdrawnForSpace >= emeraldStacksToWithdrawForSpace;
    }

    private static int affordableTrades(LocalPlayer player, ItemStack first, ItemStack second, int limit, boolean includeBoxes) {
        var needs = ingredientNeeds(first, second, 1);
        int[] costs = needs.stream().mapToInt(IngredientNeed::required).toArray();
        int[] available = needs.stream().mapToInt(need -> includeBoxes
                ? InventoryUtils.countAllMatching(player.getInventory(), need.template())
                : InventoryUtils.countDirectMatching(player.getInventory(), need.template())).toArray();
        return TradeBatchPlan.limitByResources(limit, costs, available);
    }

    private void endForMaterials(Minecraft client) {
        client.player.sendSystemMessage(Component.literal("现有材料已完成所有可支付交易，正常结束；不足一次完整报价的材料保留")
                .withStyle(ChatFormatting.GREEN));
        safeStop(client, false, "材料已用尽");
    }

    private IngredientNeed firstMissingIngredient(LocalPlayer player) {
        for (IngredientNeed need : ingredientNeeds) {
            if (InventoryUtils.countDirectMatching(player.getInventory(), need.template()) < need.required()) {
                return need;
            }
        }
        return null;
    }

    private static List<IngredientNeed> ingredientNeeds(ItemStack first, ItemStack second, int trades) {
        List<IngredientNeed> needs = new ArrayList<>();
        addIngredientNeed(needs, first, trades);
        addIngredientNeed(needs, second, trades);
        return List.copyOf(needs);
    }

    private static void addIngredientNeed(List<IngredientNeed> needs, ItemStack ingredient, int trades) {
        if (ingredient.isEmpty()) return;
        long required = (long) ingredient.getCount() * trades;
        if (required <= 0 || required > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Ingredient count exceeds integer inventory limits");
        }
        ItemStack template = ingredient.copy();
        template.setCount(1);
        for (int index = 0; index < needs.size(); index++) {
            IngredientNeed existing = needs.get(index);
            if (!ItemStack.isSameItemSameComponents(existing.template(), template)) continue;
            long combined = (long) existing.required() + required;
            if (combined > Integer.MAX_VALUE) {
                throw new IllegalArgumentException("Combined ingredient count exceeds integer inventory limits");
            }
            needs.set(index, new IngredientNeed(existing.template(), (int) combined));
            return;
        }
        needs.add(new IngredientNeed(template, (int) required));
    }

    private void reopenBoundVillager(Minecraft client) {
        if (client.player.containerMenu != client.player.inventoryMenu) return;
        Entity entity = findBoundEntity(client);
        if (!(entity instanceof Villager villager)) {
            fail(client, "准备交易原料时绑定村民已离开");
            return;
        }
        if (!interactVillager(client, villager)) {
            fail(client, "无法重新打开绑定村民的交易");
            return;
        }
        deadline = age + ClientConfig.get().menuTimeoutTicks;
        nextMerchantRetryAt = age + ClientConfig.get().merchantRetryTicks;
        state = State.WAIT_REOPENED_MERCHANT;
        status = "重新验证村民报价";
    }

    private void prepareGatewayWait() {
        positionRevisionBaseline = NetworkTracker.positionRevision();
        gatewayArmedUntil = Integer.MIN_VALUE;
        outboundTeleportSeen = false;
        state = State.WAIT_GATEWAY;
        status = "等待进入末地折跃门";
    }

    private void waitGateway(Minecraft client) {
        if (!(client.player.containerMenu instanceof MerchantMenu)) {
            fail(client, "等待传送时村民交易菜单已关闭");
            return;
        }
        if (nearEndGateway(client)) gatewayArmedUntil = age + ClientConfig.get().gatewayArmTicks;
        boolean jumped = NetworkTracker.positionRevision() > positionRevisionBaseline
                && NetworkTracker.lastPositionJumpSquared() >= teleportDistanceSquared();
        if (!outboundTeleportSeen && age <= gatewayArmedUntil && jumped) {
            outboundTeleportSeen = true;
            // Include unloading, trading and storage time; never re-arm during those phases.
            returnGate.start(age, ClientConfig.get().returnCooldownSeconds);
        }
        boolean unloaded = findBoundEntity(client) == null;
        if (outboundTeleportSeen && unloaded) {
            gatewayCountdown.arm(ClientConfig.get().postTeleportTradeDelayTicks);
            state = State.GATEWAY_DELAY;
            status = "传送完成，等待 " + ClientConfig.get().postTeleportTradeDelayTicks + " tick";
        }
    }

    private void tickGatewayDelay() {
        boolean elapsed = gatewayCountdown.tick();
        status = "传送完成，等待 " + gatewayCountdown.remaining() + " tick";
        if (elapsed) state = State.SELECT_TRADE;
    }

    private void selectTrade(Minecraft client) {
        if (!(client.player.containerMenu instanceof MerchantMenu menu) || selected == null) {
            fail(client, "交易菜单在成交前失效");
            return;
        }
        if (completedTrades >= plannedTrades) {
            finishTrading(client);
            return;
        }
        if (selected.index() < 0 || selected.index() >= menu.getOffers().size()) {
            fail(client, "成交前目标报价索引失效");
            return;
        }
        Optional<OfferSelector.Selection> current = OfferSelector.selectionAt(selected.index(),
                menu.getOffers().get(selected.index()), targetItem, targetEnchantmentId);
        if (current.isEmpty() || offerQuote == null || !offerQuote.matches(current.get())) {
            fail(client, "成交前报价失效或发生变化");
            return;
        }
        selected = current.get();
        int affordable = affordableTrades(client.player, selected.offer().getCostA(), selected.offer().getCostB(), plannedTrades, false);
        if (affordable == 0) {
            materialsExhausted = true;
            if (completedTrades > 0) finishTrading(client); else endForMaterials(client);
            return;
        }
        if (affordable < plannedTrades) {
            materialsExhausted = true; plannedTrades = affordable;
            plannedOutputItems = affordable * selectedResultTemplate.getCount();
        }
        if (merchantScreen == null || merchantScreen.getMenu() != menu) {
            if (client.gui.screen() instanceof MerchantScreen currentScreen && currentScreen.getMenu() == menu) {
                merchantScreen = currentScreen;
            } else {
                fail(client, "Item Scroller 无法取得当前村民交易界面");
                return;
            }
        }
        itemScrollerUsesBefore = selected.offer().getUses();
        waitRevision = NetworkTracker.revision();
        try {
            ItemScrollerTradeBridge.tradeEverythingPossible(client, merchantScreen, selected.index(),
                    ClientConfig.get().showAutomationScreens);
        } catch (RuntimeException exception) {
            AutoVoidTradingClient.LOGGER.warn("Item Scroller villager batch trade failed", exception);
            fail(client, "调用 Item Scroller 右键批量交易失败");
            return;
        }
        deadline = age + ClientConfig.get().syncTimeoutTicks;
        state = State.WAIT_RESULT;
        status = "Item Scroller 正在交易至本次上限";
    }

    private void waitResult(Minecraft client) {
        if (!(client.player.containerMenu instanceof MerchantMenu menu)) {
            fail(client, "等待 Item Scroller 交易结果时菜单已关闭");
            return;
        }
        if (selected == null || selected.index() >= menu.getOffers().size()) {
            fail(client, "Item Scroller 交易后目标报价索引失效");
            return;
        }
        int traded = menu.getOffers().get(selected.index()).getUses() - itemScrollerUsesBefore;
        if (traded > 0) {
            if (traded < plannedTrades && !menu.getOffers().get(selected.index()).isOutOfStock()
                    && affordableTrades(client.player, selected.offer().getCostA(), selected.offer().getCostB(), 1, false) > 0) {
                if (age >= deadline) fail(client, "Item Scroller 未完成可支付交易，请检查同步和背包空间");
                return;
            }
            resultInventorySlots.clear();
            resultInventorySlots.addAll(InventoryUtils.directMatchingSlots(
                    client.player.getInventory(), selectedResultTemplate));
            int produced = InventoryUtils.countDirectMatching(
                    client.player.getInventory(), selectedResultTemplate);
            int expected = traded * selectedResultTemplate.getCount();
            if (produced < expected || resultInventorySlots.isEmpty()) {
                if (age >= deadline) fail(client, "Item Scroller 交易产物尚未完整同步到玩家背包");
                return;
            }
            if (traded < plannedTrades) materialsExhausted = true;
            completedTrades = traded;
            finishTrading(client);
            return;
        }
        if (age >= deadline) {
            if (affordableTrades(client.player, selected.offer().getCostA(), selected.offer().getCostB(), 1, false) == 0)
                endForMaterials(client);
            else fail(client, "等待 Item Scroller 批量交易结果超时");
        }
    }

    private void pickResult(Minecraft client) {
        sendInput(client, client.player.containerMenu, 2, 0, ContainerInput.PICKUP, State.WAIT_RESULT_PICK);
        status = "交易至本次上限：" + (completedTrades + 1) + "/" + plannedTrades;
    }

    private void waitResultPick(Minecraft client) {
        ItemStack carried = client.player.containerMenu.getCarried();
        if (!carried.isEmpty() && carried.is(targetItem) && clickSettled(client)) {
            state = State.PLACE_RESULT;
        } else if (age >= deadline) fail(client, "从交易结果槽取物品时同步超时");
    }

    private void placeResult(Minecraft client) {
        int menuSlot = client.player.containerMenu.findSlot(
                client.player.getInventory(), resultInventorySlot).orElse(-1);
        ItemStack carried = client.player.containerMenu.getCarried();
        ItemStack existing = client.player.getInventory().getItem(resultInventorySlot);
        boolean accepts = existing.isEmpty() || (ItemStack.isSameItemSameComponents(existing, carried)
                && existing.getCount() + carried.getCount() <= existing.getMaxStackSize());
        if (menuSlot < 0 || carried.isEmpty() || !accepts) {
            fail(client, "交易结果中转槽被占用");
            return;
        }
        resultSlotCountBefore = existing.getCount();
        resultPlacementCount = carried.getCount();
        sendInput(client, client.player.containerMenu, menuSlot, 0,
                ContainerInput.PICKUP, State.WAIT_RESULT_PLACE);
    }

    private void waitResultPlace(Minecraft client) {
        ItemStack stored = client.player.getInventory().getItem(resultInventorySlot);
        if (client.player.containerMenu.getCarried().isEmpty() && stored.is(targetItem)
                && stored.getCount() >= resultSlotCountBefore + resultPlacementCount && clickSettled(client)) {
            if (!resultInventorySlots.contains(resultInventorySlot)) {
                resultInventorySlots.add(resultInventorySlot);
            }
            completedTrades++;
            if (!(client.player.containerMenu instanceof MerchantMenu menu)) {
                fail(client, "连续交易时村民菜单已关闭");
                return;
            }
            boolean exhausted = selected.index() >= menu.getOffers().size()
                    || menu.getOffers().get(selected.index()).isOutOfStock();
            if (completedTrades >= plannedTrades || exhausted) {
                finishTrading(client);
            } else {
                state = State.SELECT_TRADE;
            }
        } else if (age >= deadline) fail(client, "放置交易结果时同步超时");
    }

    private void finishTrading(Minecraft client) {
        if (completedTrades <= 0) {
            fail(client, "目标报价未完成任何交易");
            return;
        }
        client.player.closeContainer();
        afterOutputStorageState = State.SIGNAL_TRAPPED_CHEST;
        boxSlots = InventoryUtils.destinationBoxes(client.player.getInventory(), targetItem);
        boxIndex = 0;
        deadline = age + ClientConfig.get().menuTimeoutTicks;
        state = State.WAIT_MERCHANT_CLOSE;
        status = "已交易 " + completedTrades + " 次，将全部产物放入潜影盒";
    }

    private void openNextOutputBox(Minecraft client) {
        if (!selectNextResultSlot(client.player)) {
            if (afterOutputStorageState == State.SIGNAL_TRAPPED_CHEST) returnGate.finishStorage();
            state = afterOutputStorageState;
            return;
        }
        // Empty-box priority applies only when choosing a new destination. Reopen
        // the previous one first and inspect its live slots before replacing it.
        if (preferredOutputBoxSlot >= 0) {
            if (InventoryUtils.isUsableShulker(client.player.getInventory().getItem(preferredOutputBoxSlot))
                    && openBox(client, preferredOutputBoxSlot, State.WAIT_OUTPUT_BOX)) return;
            preferredOutputBoxSlot = -1;
        }
        if (canExpand(client, State.OPEN_OUTPUT_BOX)) return;
        while (boxIndex < boxSlots.size()) {
            int inventorySlot = boxSlots.get(boxIndex++);
            if (inventorySlot == resultInventorySlot) continue;
            if (openBox(client, inventorySlot, State.WAIT_OUTPUT_BOX)) {
                preferredOutputBoxSlot = inventorySlot;
                return;
            }
        }
        if (canExpand(client, State.OPEN_OUTPUT_BOX)) return;
        state = afterOutputStorageState;
        if (afterOutputStorageState == State.REOPEN_BOUND_VILLAGER) {
            status = "潜影盒空间不足，已有目标物品部分保留在背包";
            warnStrategy(client, "交易前清理未能存下全部已有目标物品：剩余物品保留在背包，重新验证后继续。 ");
        } else {
            returnGate.finishStorage();
            status = "潜影盒空间不足，剩余产物保留在背包";
            warnStrategy(client, "潜影盒没有可用空间：剩余交易产物将保留在普通背包，流程继续。 ");
        }
    }

    private void depositOutput(Minecraft client) {
        if (!selectNextResultSlot(client.player)) {
            closeBox(client, afterOutputStorageState);
            return;
        }
        int menuSlot = client.player.containerMenu.findSlot(
                client.player.getInventory(), resultInventorySlot).orElse(-1);
        if (menuSlot < 0 || client.player.containerMenu.getSlot(menuSlot).getItem().isEmpty()) {
            closeBox(client, afterOutputStorageState);
            return;
        }
        if (!outputBoxHasRoom(client)) {
            preferredOutputBoxSlot = -1;
            // Do not retry this full box from the cached candidate list.
            int fullSlot = activeBoxInventorySlot;
            boxSlots = boxSlots.stream().filter(slot -> slot != fullSlot).toList();
            boxIndex = 0;
            closeBox(client, State.OPEN_OUTPUT_BOX);
            return;
        }
        resultSlotCountBefore = client.player.containerMenu.getSlot(menuSlot).getItem().getCount();
        sendInput(client, client.player.containerMenu, menuSlot, 0,
                ContainerInput.QUICK_MOVE, State.WAIT_OUTPUT_CLICK);
    }

    private void waitOutputClick(Minecraft client) {
        if (!clickSettled(client)) {
            if (age >= deadline) fail(client, "回存交易产物时同步超时");
            return;
        }
        int slot = client.player.containerMenu.findSlot(client.player.getInventory(), resultInventorySlot).orElse(-1);
        ItemStack remaining = slot < 0 ? client.player.getInventory().getItem(resultInventorySlot)
                : client.player.containerMenu.getSlot(slot).getItem();
        if (remaining.isEmpty() || remaining.getCount() < resultSlotCountBefore) {
            // A partially moved stack is also progress: keep filling this same box.
            state = State.DEPOSIT_OUTPUT;
        } else if (!outputBoxHasRoom(client)) {
            preferredOutputBoxSlot = -1;
            int fullSlot = activeBoxInventorySlot;
            boxSlots = boxSlots.stream().filter(candidate -> candidate != fullSlot).toList();
            boxIndex = 0;
            closeBox(client, State.OPEN_OUTPUT_BOX);
        } else if (age >= deadline) {
            fail(client, "回存交易产物时同步超时");
        }
    }

    private boolean outputBoxHasRoom(Minecraft client) {
        var slots = client.player.containerMenu.slots;
        for (int i = 0; i < Math.min(InventoryUtils.SHULKER_SLOTS, slots.size()); i++) {
            ItemStack stored = slots.get(i).getItem();
            if (stored.isEmpty() || ItemStack.isSameItemSameComponents(stored, selectedResultTemplate)
                    && stored.getCount() < stored.getMaxStackSize()) return true;
        }
        return false;
    }

    private boolean selectNextResultSlot(LocalPlayer player) {
        for (int slot = 0; slot < InventoryUtils.PLAYER_SLOTS; slot++) {
            int menuSlot = player.containerMenu.findSlot(player.getInventory(), slot).orElse(-1);
            ItemStack stack = menuSlot < 0 ? player.getInventory().getItem(slot) : player.containerMenu.getSlot(menuSlot).getItem();
            if (!stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, selectedResultTemplate)) {
                resultInventorySlot = slot;
                return true;
            }
        }
        resultInventorySlot = -1;
        return false;
    }

    private void signalTrappedChest(Minecraft client) {
        if (client.player.containerMenu != client.player.inventoryMenu) return;
        if (!returnGate.ready(age)) {
            status = returnGate.remaining(age) > 0 ? "等待折跃门剩余冷却：" + returnGate.remaining(age) + " tick" : "等待产物收纳完成";
            return;
        }
        trackVerticalLag(client);
        if (postChestGatewayConfirmed(client)) {
            finishCycle(client);
            return;
        }
        if (trappedChestAttempts >= ClientConfig.get().maxTrappedChestAttempts) {
            if (!trappedChestHoldOpenMode) {
                enterHoldOpenStrategy(client);
            } else {
                fail(client, "保持陷阱箱打开策略仍无法建立陷阱箱菜单");
            }
            return;
        }
        Optional<BlockHitResult> target = nearestTrappedChest(client);
        if (target.isEmpty()) {
            rollbackToPostChestGateway(client, State.WAIT_TRAPPED_CHEST_TARGET,
                    "暂时找不到可见陷阱箱，回滚确认是否已进入折跃门");
            return;
        }
        BlockHitResult hit = target.get();
        face(client.player, hit.getLocation());
        if (Double.isNaN(trapVerticalBaselineY)) {
            trapVerticalBaselineY = client.player.getY();
        }
        trappedChestAttempts++;
        postChestPositionRevisionBaseline = NetworkTracker.positionRevision();
        trappedChestOpenScreenBaseline = NetworkTracker.openScreenRevision();
        client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND, hit);
        client.player.swing(InteractionHand.MAIN_HAND);
        deadline = age + ClientConfig.get().trappedChestResponseTicks;
        state = State.WAIT_TRAPPED_CHEST;
        status = "点击陷阱箱（第 " + trappedChestAttempts + "/"
                + ClientConfig.get().maxTrappedChestAttempts + " 次），等待服务端开屏包";
    }

    private void waitTrappedChestTarget(Minecraft client) {
        trackVerticalLag(client);
        if (postChestGatewayConfirmed(client)) {
            finishCycle(client);
            return;
        }
        if (nearestTrappedChest(client).isPresent()) {
            state = State.SIGNAL_TRAPPED_CHEST;
            status = "重新检测到陷阱箱";
            warnStrategy(client, "异常恢复生效：重新检测到可交互陷阱箱，继续点击阶段。 ");
            return;
        }
        if (age >= trappedChestSearchDeadline) {
            rollbackToPostChestGateway(client, State.WAIT_TRAPPED_CHEST_TARGET,
                    "等待陷阱箱超过配置时限，再次回滚确认传送状态");
            return;
        }
        status = "等待陷阱箱进入交互距离或完成加载（剩余 "
                + Math.max(0, (trappedChestSearchDeadline - age + 19) / 20) + " 秒）";
    }

    private void waitTrappedChest(Minecraft client) {
        trackVerticalLag(client);
        if (postChestGatewayConfirmed(client) && client.player.containerMenu == client.player.inventoryMenu) {
            finishCycle(client);
            return;
        }
        if (client.player.containerMenu != client.player.inventoryMenu
                && NetworkTracker.openScreenAfter(trappedChestOpenScreenBaseline,
                client.player.containerMenu.containerId)) {
            trappedChestOpenPlayerPos = client.player.blockPosition();
            chestOpenedAt = age;
            if (trappedChestHoldOpenMode) {
                holdOpenWaitFailures = 0;
                postChestGatewayDeadline = age + ClientConfig.get().postChestGatewayTimeoutTicks;
                postChestGatewayFallbackState = State.SIGNAL_TRAPPED_CHEST;
                state = State.WAIT_POST_CHEST_GATEWAY;
                status = "保持陷阱箱打开，等待玩家进入折跃门";
                warnStrategy(client, "保持打开策略已建立陷阱箱菜单：不主动关闭，持续等待传送。 ");
            } else {
                state = State.CLOSE_TRAPPED_CHEST;
            }
            return;
        }
        if (age >= deadline) {
            rollbackToPostChestGateway(client, State.SIGNAL_TRAPPED_CHEST,
                    "等待开屏包超过配置时限，回滚确认是否已进入折跃门");
        }
    }

    private void closeTrappedChest(Minecraft client) {
        if (age < chestOpenedAt + ClientConfig.get().trappedChestOpenTicks) return;
        if (!client.player.containerMenu.getCarried().isEmpty()) {
            fail(client, "陷阱箱菜单的光标物品不为空");
            return;
        }
        client.player.closeContainer();
        deadline = age + ClientConfig.get().menuTimeoutTicks;
        state = State.WAIT_TRAPPED_CHEST_CLOSE;
    }

    private void waitTrappedChestClose(Minecraft client) {
        if (client.player.containerMenu != client.player.inventoryMenu) {
            if (age >= deadline) fail(client, "关闭陷阱箱超时");
            return;
        }
        postChestGatewayDeadline = age + ClientConfig.get().postChestGatewayTimeoutTicks;
        postChestGatewayFallbackState = State.SIGNAL_TRAPPED_CHEST;
        state = State.WAIT_POST_CHEST_GATEWAY;
        status = "等待机关将玩家送入末地折跃门（第 " + trappedChestAttempts + "/"
                + ClientConfig.get().maxTrappedChestAttempts + " 次）";
    }

    private void waitPostChestGateway(Minecraft client) {
        trackVerticalLag(client);
        if (postChestGatewayConfirmed(client)) {
            finishCycle(client);
            return;
        }
        if (age >= postChestGatewayDeadline) {
            if (trappedChestHoldOpenMode
                    && client.player.containerMenu != client.player.inventoryMenu) {
                handleHoldOpenWaitTimeout(client);
            } else if (postChestGatewayFallbackState == State.WAIT_TRAPPED_CHEST_TARGET) {
                trappedChestSearchDeadline = age + ClientConfig.get().trappedChestSearchTicks;
                state = State.WAIT_TRAPPED_CHEST_TARGET;
                status = "回滚阶段未检测到传送，继续等待陷阱箱加载";
                warnStrategy(client, "阶段回滚未检测到传送：向前恢复到陷阱箱搜索阶段。 ");
            } else if (trappedChestAttempts >= ClientConfig.get().maxTrappedChestAttempts) {
                enterHoldOpenStrategy(client);
            } else {
                state = postChestGatewayFallbackState;
                status = "未检测到末地折跃门，重新点击陷阱箱";
                warnStrategy(client, "箱后传送等待超时：向前恢复并重新点击陷阱箱。 ");
            }
        }
    }

    private void enterHoldOpenStrategy(Minecraft client) {
        if (client.player.containerMenu != client.player.inventoryMenu) {
            client.player.closeContainer();
        }
        trappedChestHoldOpenMode = true;
        trappedChestAttempts = 0;
        trappedChestRecoveryAttempts = 0;
        postChestPositionRevisionBaseline = NetworkTracker.positionRevision();
        trappedChestOpenPlayerPos = null;
        trapVerticalBaselineY = client.player.getY();
        holdOpenWaitFailures = 0;
        holdOpenJumpUsed = false;
        state = State.SIGNAL_TRAPPED_CHEST;
        status = "常规开关箱达到上限，切换为保持打开策略";
        warnStrategy(client, "常规陷阱箱策略达到最大失败次数：这通常表示客户端严重掉帧、后台限帧或 tick 调度不及时；现切换为只打开、不主动关闭的兜底策略。 ");
    }

    private void handleHoldOpenWaitTimeout(Minecraft client) {
        int maximum = ClientConfig.get().maxTrappedChestAttempts;
        holdOpenWaitFailures++;
        if (holdOpenWaitFailures < maximum) {
            postChestGatewayDeadline = age + ClientConfig.get().postChestGatewayTimeoutTicks;
            status = "保持陷阱箱打开，继续等待传送（" + holdOpenWaitFailures + "/" + maximum + "）";
            warnStrategy(client, "保持打开策略尚未检测到传送：陷阱箱维持打开并继续等待。 ");
            return;
        }
        if (!holdOpenJumpUsed) {
            client.player.jumpFromGround();
            holdOpenJumpUsed = true;
            holdOpenWaitFailures = 0;
            postChestGatewayDeadline = age + ClientConfig.get().postChestGatewayTimeoutTicks;
            status = "保持打开首次达到上限，已原地跳跃并继续等待";
            warnStrategy(client, "保持打开策略首次达到最大失败次数：玩家已原地跳跃一次，开始第二批等待。 ");
            return;
        }
        fail(client, "保持陷阱箱打开并原地跳跃后，第二批等待仍达到最大失败次数");
    }

    private boolean postChestGatewayConfirmed(Minecraft client) {
        if (trappedChestAttempts == 0) return false;
        boolean positionJumped = NetworkTracker.positionRevision() > postChestPositionRevisionBaseline
                && NetworkTracker.lastPositionJumpSquared() >= teleportDistanceSquared()
                && NetworkTracker.lastPositionJumpStartedInEndGateway();
        boolean touchingGateway = insideEndGateway(client);
        if (touchingGateway || positionJumped) {
            AutoVoidTradingClient.LOGGER.debug("Post-chest gateway confirmed: touching={}, gatewayJump={}",
                    touchingGateway, positionJumped);
            if (trappedChestRecoveryAttempts > 0) {
                warnStrategy(client, "阶段回滚成功：已确认进入末地折跃门，恢复正常循环。 ");
                trappedChestRecoveryAttempts = 0;
            }
            return true;
        }
        return false;
    }

    private void rollbackToPostChestGateway(Minecraft client, State fallbackState, String reason) {
        if (++trappedChestRecoveryAttempts > ClientConfig.get().maxTrappedChestAttempts) {
            fail(client, reason + "；阶段恢复已达到次数上限");
            return;
        }
        if (trappedChestAttempts == 0) {
            postChestPositionRevisionBaseline = NetworkTracker.positionRevision();
        }
        postChestGatewayDeadline = age + ClientConfig.get().postChestGatewayTimeoutTicks;
        postChestGatewayFallbackState = fallbackState;
        state = State.WAIT_POST_CHEST_GATEWAY;
        status = reason + "（最多等待 "
                + Math.max(1, (ClientConfig.get().postChestGatewayTimeoutTicks + 19) / 20) + " 秒）";
        warnStrategy(client, "异常处理生效：" + status);
    }

    private void trackVerticalLag(Minecraft client) {
        LocalPlayer player = client.player;
        if (Double.isNaN(trapVerticalBaselineY)) {
            trapVerticalBaselineY = player.getY();
            return;
        }
        boolean gatewayPositionReceived = NetworkTracker.positionRevision() > postChestPositionRevisionBaseline
                && NetworkTracker.lastPositionJumpSquared() >= teleportDistanceSquared()
                && NetworkTracker.lastPositionJumpStartedInEndGateway();
        if (!verticalLagWarned && !gatewayPositionReceived
                && Math.abs(player.getY() - trapVerticalBaselineY)
                > ClientConfig.get().verticalLagWarningDistance) {
            verticalLagWarned = true;
            warnStrategy(client, "检测到玩家纵向位移超过配置阈值，可能存在高延迟；将继续等待服务端同步。 ");
        }
    }

    private void finishCycle(Minecraft client) {
        if (client.player.containerMenu != client.player.inventoryMenu) {
            if (!client.player.containerMenu.getCarried().isEmpty()) {
                fail(client, "传送成功后陷阱箱菜单的光标物品不为空");
                return;
            }
            client.player.closeContainer();
            deadline = age + ClientConfig.get().menuTimeoutTicks;
            status = "传送成功，关闭保持打开的陷阱箱菜单";
            return;
        }
        returnPositionCheckAt = age + ClientConfig.get().nextRoundVerifyTicks;
        state = State.WAIT_NEXT_ROUND;
        status = "等待最近的村民";
    }

    private void completeVerifiedCycle(Minecraft client) {
        if (materialsExhausted) {
            progress.finishOne(); endForMaterials(client); return;
        }
        if (progress.finishOne()) {
            client.player.sendSystemMessage(Component.translatable(
                    "message.auto_void_trading.completed", progress.completed()).withStyle(ChatFormatting.GREEN));
            resetToIdle();
            return;
        }
        clearRound();
        afterExpansionState = State.SEEK_VILLAGER;
        state = State.EXPAND_STACKED_BOXES;
        status = "等待最近的村民";
    }

    private boolean openBox(Minecraft client, int inventorySlot, State waitingState) {
        if (client.player.containerMenu != client.player.inventoryMenu
                || !client.player.inventoryMenu.getCarried().isEmpty()) return false;
        ItemStack box = client.player.getInventory().getItem(inventorySlot);
        if (!InventoryUtils.isUsableShulker(box)) return false;
        int menuSlot = client.player.inventoryMenu.findSlot(client.player.getInventory(), inventorySlot).orElse(-1);
        if (menuSlot < 0) return false;
        waitRevision = NetworkTracker.revision();
        activeBoxInventorySlot = inventorySlot;
        if (!QuickShulkerBridge.open(box, menuSlot)) return false;
        deadline = age + ClientConfig.get().menuTimeoutTicks;
        state = waitingState;
        return true;
    }

    private void waitForBox(Minecraft client, State next) {
        AbstractContainerMenu menu = client.player.containerMenu;
        if (menu != client.player.inventoryMenu && menu.slots.size() >= InventoryUtils.SHULKER_SLOTS + 36
                && NetworkTracker.contentAfter(waitRevision, menu.containerId)) {
            state = next;
            return;
        }
        if (age >= deadline) fail(client, "等待 Quick Shulker 菜单超时");
    }

    private void closeBox(Minecraft client, State next) {
        if (!client.player.containerMenu.getCarried().isEmpty()) {
            fail(client, "关闭潜影盒前光标物品不为空");
            return;
        }
        boxCloseRevision = NetworkTracker.revision();
        boxClosedAt = age;
        client.player.closeContainer();
        activeBoxInventorySlot = -1;
        deadline = age + ClientConfig.get().menuTimeoutTicks;
        afterBoxCloseState = next;
        state = State.WAIT_BOX_CLOSE;
    }

    private void waitBoxClose(Minecraft client) {
        if (client.player.containerMenu == client.player.inventoryMenu
                && age > boxClosedAt
                && (NetworkTracker.revision() > boxCloseRevision
                || age >= boxClosedAt + ClientConfig.get().boxCloseFallbackTicks)) {
            if (afterBoxCloseState == State.SIGNAL_TRAPPED_CHEST) {
                // Recheck after closing the box, before authorizing any return interaction.
                if (selectNextResultSlot(client.player)) { state = State.OPEN_OUTPUT_BOX; return; }
                returnGate.finishStorage();
            }
            state = afterBoxCloseState;
        } else if (age >= deadline) {
            fail(client, "等待潜影盒关闭与库存同步超时");
        }
    }

    private void waitNextRound(Minecraft client) {
        if (age < returnPositionCheckAt) return;
        if (trappedChestOpenPlayerPos != null
                && trappedChestOpenPlayerPos.equals(client.player.blockPosition())) {
            if (trappedChestAttempts >= ClientConfig.get().maxTrappedChestAttempts) {
                if (!trappedChestHoldOpenMode) {
                    enterHoldOpenStrategy(client);
                } else {
                    fail(client, "保持陷阱箱打开策略达到上限后，坐标复核仍未检测到传送");
                }
            } else {
                state = State.SIGNAL_TRAPPED_CHEST;
                status = "坐标复核未发生变化，重新点击陷阱箱";
                warnStrategy(client, "坐标复核发现玩家没有完成传送：回到陷阱箱点击阶段。 ");
            }
            return;
        }
        completeVerifiedCycle(client);
    }

    private void waitInventoryMenu(Minecraft client, State next) {
        if (client.player.containerMenu == client.player.inventoryMenu) {
            afterExpansionState = next;
            state = State.EXPAND_STACKED_BOXES;
        } else if (age >= deadline) {
            fail(client, "等待容器关闭超时");
        }
    }

    private List<InventoryUtils.RequiredStack> expansionRequirements() {
        return ingredientNeeds.stream().map(need -> new InventoryUtils.RequiredStack(
                need.template(), need.required(), 0)).toList();
    }
    private int neededStackedBox(Minecraft client, State next) {
        if (next == State.OPEN_EMERALD_BOX)
            return InventoryUtils.stackedIngredientBox(client.player.getInventory(), expansionRequirements());
        if (next == State.OPEN_OUTPUT_BOX && selectNextResultSlot(client.player)) {
            if (preferredOutputBoxSlot >= 0 && InventoryUtils.isUsableShulker(
                    client.player.getInventory().getItem(preferredOutputBoxSlot))) return -1;
            return InventoryUtils.stackedOutputBox(client.player.getInventory(), selectedResultTemplate);
        }
        return -1;
    }
    private boolean canExpand(Minecraft client, State next) {
        int empty = 0;
        for (int i = 0; i < InventoryUtils.PLAYER_SLOTS; i++)
            if (client.player.getInventory().getItem(i).isEmpty()) empty++;
        if (empty <= 1 || neededStackedBox(client, next) < 0) return false;
        afterExpansionState = next; state = State.EXPAND_STACKED_BOXES; return true;
    }
    private void resumeAfterExpansion(Minecraft client) {
        if (afterExpansionState == State.OPEN_OUTPUT_BOX)
            boxSlots = InventoryUtils.destinationBoxes(client.player.getInventory(), targetItem);
        else if (afterExpansionState == State.OPEN_EMERALD_BOX)
            boxSlots = InventoryUtils.ingredientSourceBoxes(client.player.getInventory(), expansionRequirements());
        boxIndex = 0; state = afterExpansionState;
    }
    private void expandStackedBoxes(Minecraft client) {
        var player = client.player;
        if (player.containerMenu != player.inventoryMenu) return;
        if (!player.inventoryMenu.getCarried().isEmpty()) { fail(client, "展开潜影盒前光标不为空"); return; }
        splitSource = neededStackedBox(client, afterExpansionState);
        splitDestination = InventoryUtils.firstEmptyInventorySlot(player.getInventory());
        int emptySlots = 0;
        for (int i = 0; i < InventoryUtils.PLAYER_SLOTS; i++) if (player.getInventory().getItem(i).isEmpty()) emptySlots++;
        if (emptySlots <= 1) splitDestination = -1;
        if (splitSource < 0 || splitDestination < 0) {
            if (splitSource >= 0 && !stackedBoxNoticeSent) {
                player.sendSystemMessage(Component.literal("背包空位不足，未展开的潜影盒堆叠保留；先使用单个盒子和背包空间")
                        .withStyle(ChatFormatting.YELLOW));
                stackedBoxNoticeSent = true;
            }
            if (afterExpansionState == State.OPEN_OUTPUT_BOX) {
                boxSlots = InventoryUtils.destinationBoxes(player.getInventory(), targetItem); boxIndex = 0;
            } else if (afterExpansionState == State.OPEN_EMERALD_BOX) {
                boxSlots = InventoryUtils.ingredientSourceBoxes(player.getInventory(), ingredientNeeds.stream()
                        .map(need -> new InventoryUtils.RequiredStack(need.template(), need.required(), need.template().is(Items.EMERALD)
                                ? emeraldStacksToWithdrawForSpace : 0)).toList()); boxIndex = 0;
            }
            state = afterExpansionState; return;
        }
        splitTemplate = player.getInventory().getItem(splitSource).copy();
        int sourceSlot = player.inventoryMenu.findSlot(player.getInventory(), splitSource).orElse(-1);
        sendInput(client, player.inventoryMenu, sourceSlot, 0, ContainerInput.PICKUP, State.WAIT_SPLIT_PICK);
        status = "逐个展开堆叠潜影盒";
    }
    private boolean splitMenuValid(Minecraft client) {
        if (client.player.containerMenu == client.player.inventoryMenu) return true;
        fail(client, "展开潜影盒时背包菜单被替换"); return false;
    }
    private void waitSplitPickup(Minecraft client) {
        if (!splitMenuValid(client)) return;
        var cursor = client.player.inventoryMenu.getCarried();
        if (ItemStack.isSameItemSameComponents(cursor, splitTemplate) && cursor.getCount() == splitTemplate.getCount()
                && client.player.getInventory().getItem(splitSource).isEmpty() && clickSettled(client)) {
            int slot = client.player.inventoryMenu.findSlot(client.player.getInventory(), splitDestination).orElse(-1);
            if (!client.player.getInventory().getItem(splitDestination).isEmpty()) { fail(client, "展开潜影盒目标槽被占用"); return; }
            sendInput(client, client.player.inventoryMenu, slot, 1, ContainerInput.PICKUP, State.WAIT_SPLIT_ONE);
        } else if (age >= deadline) fail(client, "取出潜影盒堆叠时同步超时");
    }
    private void waitSplitOne(Minecraft client) {
        if (!splitMenuValid(client)) return;
        var placed = client.player.getInventory().getItem(splitDestination);
        var cursor = client.player.inventoryMenu.getCarried();
        if (ItemStack.isSameItemSameComponents(placed, splitTemplate) && placed.getCount() == 1
                && ItemStack.isSameItemSameComponents(cursor, splitTemplate) && cursor.getCount() == splitTemplate.getCount() - 1
                && clickSettled(client)) {
            if (!client.player.getInventory().getItem(splitSource).isEmpty()) { fail(client, "潜影盒原槽被占用，保留光标物品"); return; }
            int slot = client.player.inventoryMenu.findSlot(client.player.getInventory(), splitSource).orElse(-1);
            sendInput(client, client.player.inventoryMenu, slot, 0, ContainerInput.PICKUP, State.WAIT_SPLIT_RETURN);
        } else if (age >= deadline) fail(client, "分离单个潜影盒时同步超时");
    }
    private void waitSplitReturn(Minecraft client) {
        if (!splitMenuValid(client)) return;
        var remainder = client.player.getInventory().getItem(splitSource);
        if (client.player.inventoryMenu.getCarried().isEmpty() && ItemStack.isSameItemSameComponents(remainder, splitTemplate)
                && remainder.getCount() == splitTemplate.getCount() - 1 && clickSettled(client)) {
            splitTemplate = ItemStack.EMPTY; state = State.EXPAND_STACKED_BOXES;
            // Resume immediately after one split; use that single box before requesting another.
            resumeAfterExpansion(client);
        } else if (age >= deadline) fail(client, "放回剩余潜影盒时同步超时；物品保留，请检查服务端堆叠规则");
    }

    private void sendInput(Minecraft client, AbstractContainerMenu menu, int slot, int button,
                           ContainerInput input, State waitState) {
        if (client.gameMode == null || slot < 0 || slot >= menu.slots.size()) {
            fail(client, "容器槽位无效");
            return;
        }
        waitRevision = NetworkTracker.revision();
        waitContainerId = menu.containerId;
        waitStateId = menu.getStateId();
        clickSentAt = age;
        deadline = age + ClientConfig.get().syncTimeoutTicks;
        client.gameMode.handleContainerInput(menu.containerId, slot, button, input, client.player);
        state = waitState;
    }

    private boolean clickSettled(Minecraft client) {
        AbstractContainerMenu menu = client.player.containerMenu;
        return menu.containerId == waitContainerId
                && (NetworkTracker.confirmedAfter(waitRevision, waitContainerId,
                waitStateId, menu.getStateId()) || age > clickSentAt);
    }

    private boolean interactVillager(Minecraft client, Villager villager) {
        Vec3 point = villager.getEyePosition();
        face(client.player, point);
        EntityHitResult hit = new EntityHitResult(villager, point);
        try {
            client.gameMode.interact(client.player, villager, hit, InteractionHand.MAIN_HAND);
            client.player.swing(InteractionHand.MAIN_HAND);
            return true;
        } catch (RuntimeException exception) {
            AutoVoidTradingClient.LOGGER.warn("Villager interaction failed", exception);
            return false;
        }
    }

    private static boolean visibleEntity(Minecraft client, Entity entity) {
        Vec3 eye = client.player.getEyePosition();
        Vec3 target = entity.getEyePosition();
        BlockHitResult hit = client.level.clip(new ClipContext(
                eye, target, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, client.player));
        return hit.getType() == HitResult.Type.MISS
                || eye.distanceToSqr(hit.getLocation()) >= eye.distanceToSqr(target) - 1.0E-4;
    }

    private Entity findBoundEntity(Minecraft client) {
        if (boundVillagerUuid == null || client.level == null) return null;
        for (Entity entity : client.level.entitiesForRendering()) {
            if (boundVillagerUuid.equals(entity.getUUID())) return entity;
        }
        return null;
    }

    private static void face(LocalPlayer player, Vec3 target) {
        Vec3 delta = target.subtract(player.getEyePosition());
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        float yaw = (float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, horizontal));
        player.setYRot(yaw);
        player.setXRot(pitch);
        player.yHeadRot = yaw;
    }

    private static boolean nearEndGateway(Minecraft client) {
        BlockPos center = client.player.blockPosition();
        int radius = ClientConfig.get().gatewaySearchRadius;
        for (BlockPos pos : BlockPos.betweenClosed(
                center.offset(-radius, -radius, -radius), center.offset(radius, radius, radius))) {
            if (client.level.getBlockState(pos).is(Blocks.END_GATEWAY)) return true;
        }
        return false;
    }

    private static boolean insideEndGateway(Minecraft client) {
        BlockPos feet = client.player.blockPosition();
        return client.level.getBlockState(feet).is(Blocks.END_GATEWAY)
                || client.level.getBlockState(feet.above()).is(Blocks.END_GATEWAY);
    }

    private static Optional<BlockHitResult> nearestTrappedChest(Minecraft client) {
        Vec3 eye = client.player.getEyePosition();
        List<BlockHitResult> hits = new ArrayList<>();
        BlockPos center = client.player.blockPosition();
        double searchDistance = ClientConfig.get().trappedChestSearchDistance;
        int scanRadius = (int) Math.ceil(searchDistance);
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-scanRadius, -scanRadius, -scanRadius),
                center.offset(scanRadius, scanRadius, scanRadius))) {
            if (!client.level.getBlockState(pos).is(Blocks.TRAPPED_CHEST)) continue;
            Vec3 target = Vec3.atCenterOf(pos);
            if (eye.distanceToSqr(target) > searchDistance * searchDistance) continue;
            BlockHitResult ray = client.level.clip(new ClipContext(
                    eye, target, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, client.player));
            if (ray.getType() == HitResult.Type.BLOCK && ray.getBlockPos().equals(pos)) hits.add(ray);
        }
        return hits.stream().min(Comparator.comparingDouble(hit -> eye.distanceToSqr(hit.getLocation())));
    }

    private static double teleportDistanceSquared() {
        double distance = ClientConfig.get().teleportDistance;
        return distance * distance;
    }

    public boolean shouldHideScreen(Screen screen) {
        if (screen instanceof MerchantScreen current) merchantScreen = current;
        if (!isRunning() || ClientConfig.get().showAutomationScreens
                || !(screen instanceof AbstractContainerScreen<?>)) {
            return false;
        }
        if (screen instanceof MerchantScreen) {
            return switch (state) {
                case WAIT_MERCHANT, READ_OFFERS, WAIT_REOPENED_MERCHANT,
                     WAIT_GATEWAY, GATEWAY_DELAY, SELECT_TRADE, WAIT_RESULT,
                     PICK_RESULT, WAIT_RESULT_PICK, PLACE_RESULT, WAIT_RESULT_PLACE -> true;
                default -> false;
            };
        }
        return switch (state) {
            case WAIT_EMERALD_BOX, WITHDRAW_EMERALD, WAIT_EMERALD_CLICK, CLOSE_EMERALD_BOX,
                 WAIT_OUTPUT_BOX, DEPOSIT_OUTPUT, WAIT_OUTPUT_CLICK, CLOSE_OUTPUT_BOX,
                 WAIT_TRAPPED_CHEST, CLOSE_TRAPPED_CHEST, WAIT_TRAPPED_CHEST_CLOSE -> true;
            default -> false;
        };
    }

    private void safeStop(Minecraft client, boolean error, String reason) {
        LocalPlayer player = client.player;
        if (player != null && player.containerMenu != null) {
            if (!player.containerMenu.getCarried().isEmpty()) {
                int empty = InventoryUtils.firstEmptyInventorySlot(player.getInventory());
                int menuSlot = empty < 0 ? -1 : player.containerMenu.findSlot(player.getInventory(), empty).orElse(-1);
                if (client.gameMode != null && menuSlot >= 0) {
                    client.gameMode.handleContainerInput(player.containerMenu.containerId, menuSlot, 0,
                            ContainerInput.PICKUP, player);
                    state = State.STOPPING;
                    return;
                }
                player.sendSystemMessage(Component.literal("自动虚空交易无法安全放回光标物品，请手动处理")
                        .withStyle(ChatFormatting.RED));
                resetToIdle();
                return;
            }
            if (player.containerMenu != player.inventoryMenu) player.closeContainer();
            if (error) {
                player.sendSystemMessage(Component.translatable("message.auto_void_trading.error", reason)
                        .withStyle(ChatFormatting.RED));
            } else {
                player.sendSystemMessage(Component.translatable("message.auto_void_trading.stopped")
                        .withStyle(ChatFormatting.YELLOW));
            }
        }
        resetToIdle();
    }

    private void fail(Minecraft client, String reason) {
        AutoVoidTradingClient.LOGGER.warn("Auto Void Trading stopped: {} (state={})", reason, state);
        safeStop(client, true, reason);
    }

    private void error(Minecraft client, String reason) {
        if (client.player != null) client.player.sendSystemMessage(Component.translatable(
                "message.auto_void_trading.error", reason).withStyle(ChatFormatting.RED));
    }

    private void warnStrategy(Minecraft client, String message) {
        AutoVoidTradingClient.LOGGER.info("Automation recovery: {} (state={})", message, state);
        if (ClientConfig.get().showDebugMessages && client.player != null) {
            client.player.sendSystemMessage(Component.literal("[Auto Void Trading] " + message.trim())
                    .withStyle(ChatFormatting.YELLOW));
        }
    }

    private void forceStop(Minecraft client, String reason) {
        if (client.player != null) error(client, reason);
        resetToIdle();
    }

    private void clearRound() {
        boundVillagerUuid = null;
        selected = null;
        offerQuote = null;
        emeraldCost = 0;
        plannedTrades = 0;
        plannedOutputItems = 0;
        completedTrades = 0;
        materialsExhausted = false;
        splitTemplate = ItemStack.EMPTY;
        stackedBoxNoticeSent = false;
        emeraldStacksToWithdrawForSpace = 0;
        emeraldStacksWithdrawnForSpace = 0;
        ingredientNeeds = List.of();
        itemScrollerUsesBefore = 0;
        revalidating = false;
        selectedResultTemplate = ItemStack.EMPTY;
        merchantScreen = null;
        boxSlots = List.of();
        boxIndex = 0;
        activeBoxInventorySlot = -1;
        resultInventorySlot = -1;
        resultSlotCountBefore = 0;
        resultPlacementCount = 0;
        resultInventorySlots.clear();
        afterOutputStorageState = State.SIGNAL_TRAPPED_CHEST;
        nextMerchantRetryAt = 0;
        trappedChestAttempts = 0;
        trappedChestRecoveryAttempts = 0;
        trappedChestHoldOpenMode = false;
        holdOpenWaitFailures = 0;
        holdOpenJumpUsed = false;
        trappedChestSearchDeadline = 0;
        postChestGatewayDeadline = 0;
        postChestGatewayFallbackState = State.SIGNAL_TRAPPED_CHEST;
        postChestPositionRevisionBaseline = 0;
        trappedChestOpenScreenBaseline = 0;
        trappedChestOpenPlayerPos = null;
        returnPositionCheckAt = 0;
        trapVerticalBaselineY = Double.NaN;
        verticalLagWarned = false;
        gatewayCountdown.arm(0);
    }

    private void resetToIdle() {
        preferredOutputBoxSlot = -1;
        state = State.IDLE;
        status = "空闲";
        stopRequested = false;
        targetEnchantmentId = null;
        clearRound();
    }
}
