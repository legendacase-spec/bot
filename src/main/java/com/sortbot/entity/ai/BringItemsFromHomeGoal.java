package com.sortbot.entity.ai;

import com.sortbot.entity.SortBotEntity;
import com.sortbot.entity.SortBotEntity.TaskMode;
import com.sortbot.state.ChestCategoryState;
import com.sortbot.state.ChestCategoryState.ChestTarget;
import com.sortbot.util.SortBotItemHelper;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.registry.Registry;

import java.util.EnumSet;
import java.util.List;

public class BringItemsFromHomeGoal extends Goal {
    private enum Phase {
        TO_HOME,
        RETURNING
    }

    private static final double ARRIVE_HOME_SQ = 9.0;
    private static final double ARRIVE_OWNER_SQ = 6.25;

    private final SortBotEntity bot;
    private final StuckTracker stuckTracker = new StuckTracker();
    private Phase phase = Phase.TO_HOME;
    private int fetchedCount = 0;

    public BringItemsFromHomeGoal(SortBotEntity bot) {
        this.bot = bot;
        this.setControls(EnumSet.of(Control.MOVE, Control.LOOK));
    }

    @Override
    public boolean canStart() {
        return bot.getTaskMode() == TaskMode.BRING_ITEMS && bot.getRequestedBringItem() != null;
    }

    @Override
    public boolean shouldContinue() {
        return bot.getTaskMode() == TaskMode.BRING_ITEMS && bot.getRequestedBringItem() != null;
    }

    @Override
    public void start() {
        phase = Phase.TO_HOME;
        fetchedCount = 0;
        stuckTracker.reset(bot);
        bot.setCurrentTaskLabel("Going home for items");
    }

    @Override
    public void stop() {
        bot.getNavigation().stop();
    }

    @Override
    public void tick() {
        ServerPlayerEntity owner = bot.getOnlineOwner();
        BlockPos home = bot.getHomePos();
        Item targetItem = bot.getRequestedBringItem();
        int requested = bot.getRequestedBringAmount();

        if (home == null || targetItem == null || !(bot.world instanceof ServerWorld)) {
            finishTask(owner, "Bring cancelled: missing home or item.");
            return;
        }

        bot.spawnWorkParticles();
        double speed = bot.getMoveSpeedMultiplier();

        if (phase == Phase.TO_HOME) {
            Vec3d homeVec = Vec3d.ofCenter(home);
            bot.getNavigation().startMovingTo(homeVec.x, homeVec.y, homeVec.z, speed);
            stuckTracker.tick(bot, homeVec, speed);

            if (bot.squaredDistanceTo(homeVec) <= ARRIVE_HOME_SQ) {
                ServerWorld world = (ServerWorld) bot.world;
                ChestCategoryState state = ChestCategoryState.get(world.getServer());
                List<ChestTarget> chests = state.findChestsNearHome(world, home, SortBotEntity.CHEST_SCAN_RADIUS, owner);

                if (chests.isEmpty()) {
                    finishTask(owner, "No accessible chests found near home.");
                    return;
                }

                fetchedCount = SortBotItemHelper.extractExact(chests, targetItem, requested, bot.getBotInventory());
                String itemName = Registry.ITEM.getId(targetItem).getPath();

                if (fetchedCount <= 0) {
                    finishTask(owner, "Could not find any " + itemName + " near home (or my inventory is full).");
                    return;
                }

                phase = Phase.RETURNING;
                stuckTracker.reset(bot);
                bot.setCurrentTaskLabel("Delivering " + fetchedCount + "x " + itemName);
                if (owner != null && fetchedCount < requested) {
                    bot.notifyOwner(owner, "Only found " + fetchedCount + "/" + requested + "x " + itemName + ". Bringing what I have.");
                }
            }
        } else {
            if (owner == null || owner.world != bot.world) {
                bot.setCurrentTaskLabel("Holding " + fetchedCount + " delivered items");
                bot.setTaskMode(TaskMode.STAY);
                bot.clearBringRequest();
                return;
            }
            bot.getNavigation().startMovingTo(owner, speed);
            stuckTracker.tick(bot, owner.getPos(), speed);

            if (bot.squaredDistanceTo(owner) <= ARRIVE_OWNER_SQ) {
                int delivered = deliverToOwner(owner, targetItem, fetchedCount);
                String itemName = Registry.ITEM.getId(targetItem).getPath();
                finishTask(owner, "Delivered " + delivered + "x " + itemName + ".");
            }
        }
    }

    private int deliverToOwner(ServerPlayerEntity owner, Item targetItem, int maxDeliver) {
        int remaining = maxDeliver;
        for (int i = 0; i < bot.getBotInventory().size() && remaining > 0; i++) {
            ItemStack slot = bot.getBotInventory().getStack(i);
            if (slot.isEmpty() || slot.getItem() != targetItem) {
                continue;
            }
            int take = Math.min(slot.getCount(), remaining);
            ItemStack gift = slot.split(take);
            if (slot.isEmpty()) {
                bot.getBotInventory().setStack(i, ItemStack.EMPTY);
            }
            if (!owner.inventory.insertStack(gift)) {
                owner.dropItem(gift, false);
            }
            remaining -= take;
        }
        bot.getBotInventory().markDirty();
        return maxDeliver - remaining;
    }

    private void finishTask(ServerPlayerEntity owner, String message) {
        bot.clearBringRequest();
        bot.setTaskMode(TaskMode.FOLLOW);
        bot.setCurrentTaskLabel("Following owner");
        if (owner != null) {
            bot.notifyOwner(owner, message);
        }
    }
}
