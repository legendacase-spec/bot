package com.sortbot.entity.ai;

import com.sortbot.entity.SortBotEntity;
import com.sortbot.entity.SortBotEntity.TaskMode;
import com.sortbot.state.ChestCategoryState;
import com.sortbot.state.ChestCategoryState.ChestTarget;
import com.sortbot.util.SortBotItemHelper;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

public class DepositAndSortGoal extends Goal {
    private enum Phase {
        TO_OWNER,
        TO_HOME
    }

    private static final double ARRIVE_OWNER_SQ = 6.25;
    private static final double ARRIVE_HOME_SQ = 9.0;

    private final SortBotEntity bot;
    private final StuckTracker stuckTracker = new StuckTracker();
    private Phase phase = Phase.TO_HOME;

    public DepositAndSortGoal(SortBotEntity bot) {
        this.bot = bot;
        this.setControls(EnumSet.of(Control.MOVE, Control.LOOK));
    }

    @Override
    public boolean canStart() {
        TaskMode mode = bot.getTaskMode();
        return mode == TaskMode.COME_COLLECT
                || mode == TaskMode.DEPOSIT
                || mode == TaskMode.SORT
                || mode == TaskMode.CLEAR;
    }

    @Override
    public boolean shouldContinue() {
        return canStart();
    }

    @Override
    public void start() {
        stuckTracker.reset(bot);
        phase = bot.getTaskMode() == TaskMode.COME_COLLECT ? Phase.TO_OWNER : Phase.TO_HOME;
    }

    @Override
    public void stop() {
        bot.getNavigation().stop();
    }

    @Override
    public void tick() {
        ServerPlayerEntity owner = bot.getOnlineOwner();
        BlockPos home = bot.getHomePos();
        TaskMode mode = bot.getTaskMode();

        if (home == null || !(bot.world instanceof ServerWorld)) {
            finish(owner, "Task cancelled: home position is not set.");
            return;
        }

        bot.spawnWorkParticles();
        double speed = bot.getMoveSpeedMultiplier();

        if (phase == Phase.TO_OWNER) {
            if (owner == null || owner.world != bot.world) {
                phase = Phase.TO_HOME;
                stuckTracker.reset(bot);
                return;
            }
            bot.setCurrentTaskLabel("Collecting from owner");
            bot.getNavigation().startMovingTo(owner, speed);
            stuckTracker.tick(bot, owner.getPos(), speed);

            if (bot.squaredDistanceTo(owner) <= ARRIVE_OWNER_SQ) {
                int taken = pullNonHotbarItemsFromOwner(owner);
                bot.notifyOwner(owner, taken > 0
                        ? "Took " + taken + " item(s) to sort at home."
                        : "No extra items to take; sorting my own inventory at home.");
                phase = Phase.TO_HOME;
                stuckTracker.reset(bot);
            }
            return;
        }

        Vec3d homeVec = Vec3d.ofCenter(home);
        bot.setCurrentTaskLabel(mode == TaskMode.SORT ? "Sorting home chests" : "Returning home to deposit");
        bot.getNavigation().startMovingTo(homeVec.x, homeVec.y, homeVec.z, speed);
        stuckTracker.tick(bot, homeVec, speed);

        if (bot.squaredDistanceTo(homeVec) <= ARRIVE_HOME_SQ) {
            ServerWorld world = (ServerWorld) bot.world;
            ChestCategoryState state = ChestCategoryState.get(world.getServer());
            List<ChestTarget> chests = state.findChestsNearHome(world, home, SortBotEntity.CHEST_SCAN_RADIUS, owner);

            if (chests.isEmpty()) {
                finish(owner, "No accessible chests found within " + SortBotEntity.CHEST_SCAN_RADIUS + " blocks of home.");
                return;
            }

            if (mode == TaskMode.SORT) {
                int deposited = depositBotInventory(state, chests);
                int moved = sortAcrossHomeChests(state, chests);
                finish(owner, "Sorted chests (" + deposited + " deposited, " + moved + " reorganized).");
            } else if (mode == TaskMode.CLEAR) {
                int deposited = depositBotInventory(state, chests);
                int dropped = dropRemainingBotItems();
                if (dropped > 0) {
                    finish(owner, "Cleared inventory (" + deposited + " stored, " + dropped + " dropped at home).");
                } else {
                    finish(owner, "Cleared inventory (" + deposited + " stored in chests).");
                }
            } else {
                int deposited = depositBotInventory(state, chests);
                boolean hasLeftover = !SortBotItemHelper.isInventoryEmpty(bot.getBotInventory());
                finish(owner, hasLeftover
                        ? "Deposited " + deposited + " item(s); some items did not fit."
                        : "Deposited " + deposited + " item(s) into home chests.");
            }
        }
    }

    private int pullNonHotbarItemsFromOwner(ServerPlayerEntity owner) {
        int moved = 0;
        for (int i = 9; i < 36; i++) {
            ItemStack playerStack = owner.inventory.getStack(i);
            if (playerStack.isEmpty()) {
                continue;
            }
            ItemStack leftover = SortBotItemHelper.insertInto(bot.getBotInventory(), playerStack);
            int delta = playerStack.getCount() - leftover.getCount();
            if (delta > 0) {
                moved += delta;
                owner.inventory.setStack(i, leftover.isEmpty() ? ItemStack.EMPTY : leftover);
            }
        }
        if (moved > 0) {
            owner.inventory.markDirty();
        }
        return moved;
    }

    private int depositBotInventory(ChestCategoryState state, List<ChestTarget> chests) {
        int movedCount = 0;
        for (int i = 0; i < bot.getBotInventory().size(); i++) {
            ItemStack stack = bot.getBotInventory().getStack(i);
            if (stack.isEmpty()) {
                continue;
            }
            ItemStack working = stack.copy();
            int initial = working.getCount();
            int safety = 0;
            while (!working.isEmpty() && safety++ < chests.size() + 2) {
                Optional<ChestTarget> best = state.resolveBestChest(chests, working);
                if (!best.isPresent()) {
                    break;
                }
                ItemStack leftover = SortBotItemHelper.insertInto(best.get().inventory, working);
                if (leftover.getCount() == working.getCount()) {
                    break;
                }
                working = leftover;
            }
            int placed = initial - working.getCount();
            if (placed > 0) {
                movedCount += placed;
                bot.getBotInventory().setStack(i, working.isEmpty() ? ItemStack.EMPTY : working);
            }
        }
        bot.getBotInventory().markDirty();
        return movedCount;
    }

    private int sortAcrossHomeChests(ChestCategoryState state, List<ChestTarget> chests) {
        int moved = 0;
        List<ChestTarget> categorized = new ArrayList<>();
        for (ChestTarget t : chests) {
            if (t.category != null) {
                categorized.add(t);
            }
        }
        if (categorized.isEmpty()) {
            return 0;
        }

        for (ChestTarget source : chests) {
            for (int i = 0; i < source.inventory.size(); i++) {
                ItemStack stack = source.inventory.getStack(i);
                if (stack.isEmpty()) {
                    continue;
                }
                if (source.category != null && source.category == SortBotItemHelper.inferCategory(stack)) {
                    continue;
                }
                Optional<ChestTarget> targetOpt = state.resolveBestChest(categorized, stack);
                if (!targetOpt.isPresent() || targetOpt.get().pos.equals(source.pos)) {
                    continue;
                }
                ItemStack leftover = SortBotItemHelper.insertInto(targetOpt.get().inventory, stack);
                int delta = stack.getCount() - leftover.getCount();
                if (delta > 0) {
                    moved += delta;
                    source.inventory.setStack(i, leftover.isEmpty() ? ItemStack.EMPTY : leftover);
                    source.inventory.markDirty();
                }
            }
        }
        return moved;
    }

    private int dropRemainingBotItems() {
        int dropped = 0;
        for (int i = 0; i < bot.getBotInventory().size(); i++) {
            ItemStack stack = bot.getBotInventory().getStack(i);
            if (!stack.isEmpty()) {
                dropped += stack.getCount();
                bot.dropStack(stack.copy());
                bot.getBotInventory().setStack(i, ItemStack.EMPTY);
            }
        }
        bot.getBotInventory().markDirty();
        return dropped;
    }

    private void finish(ServerPlayerEntity owner, String message) {
        bot.setTaskMode(TaskMode.FOLLOW);
        bot.setCurrentTaskLabel("Following owner");
        if (owner != null) {
            bot.notifyOwner(owner, message);
        }
    }
}
