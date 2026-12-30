package com.sortbot.entity.ai;

import com.sortbot.entity.SortBotEntity;
import com.sortbot.entity.SortBotEntity.TaskMode;
import com.sortbot.util.SortBotItemHelper;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Box;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

public class CollectItemsGoal extends Goal {
    private static final double PICKUP_DISTANCE_SQ = 3.24;

    private final SortBotEntity bot;
    private final StuckTracker stuckTracker = new StuckTracker();
    private ItemEntity targetItem;
    private int scanCooldown = 0;

    public CollectItemsGoal(SortBotEntity bot) {
        this.bot = bot;
        this.setControls(EnumSet.of(Control.MOVE, Control.LOOK));
    }

    @Override
    public boolean canStart() {
        TaskMode mode = bot.getTaskMode();
        boolean explicit = mode == TaskMode.COLLECT_NEARBY;
        boolean passive = bot.isAutoCollect() && (mode == TaskMode.FOLLOW || mode == TaskMode.IDLE);
        if (!explicit && !passive) {
            return false;
        }
        if (--scanCooldown > 0) {
            return false;
        }
        scanCooldown = explicit ? 5 : 20;

        targetItem = findNearestPickupableItem();
        if (targetItem == null) {
            if (explicit) {
                ServerPlayerEntity owner = bot.getOnlineOwner();
                if (owner != null) {
                    bot.notifyOwner(owner, "No more nearby items to collect.");
                }
                bot.setTaskMode(TaskMode.FOLLOW);
                bot.setCurrentTaskLabel("Following owner");
            }
            return false;
        }
        return true;
    }

    @Override
    public boolean shouldContinue() {
        TaskMode mode = bot.getTaskMode();
        if (mode != TaskMode.COLLECT_NEARBY && !(bot.isAutoCollect() && (mode == TaskMode.FOLLOW || mode == TaskMode.IDLE))) {
            return false;
        }
        return targetItem != null && targetItem.isAlive() && !targetItem.getStack().isEmpty();
    }

    @Override
    public void start() {
        stuckTracker.reset(bot);
        if (targetItem != null) {
            bot.getNavigation().startMovingTo(targetItem, bot.getMoveSpeedMultiplier());
        }
    }

    @Override
    public void stop() {
        targetItem = null;
        bot.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (targetItem == null || !targetItem.isAlive()) {
            return;
        }
        bot.spawnWorkParticles();
        bot.getLookControl().lookAt(targetItem, 10.0F, bot.getLookPitchSpeed());
        double speed = bot.getMoveSpeedMultiplier();
        bot.getNavigation().startMovingTo(targetItem, speed);
        stuckTracker.tick(bot, targetItem.getPos(), speed);

        if (bot.squaredDistanceTo(targetItem) <= PICKUP_DISTANCE_SQ) {
            ItemStack stack = targetItem.getStack();
            ItemStack leftover = SortBotItemHelper.insertInto(bot.getBotInventory(), stack);
            if (leftover.isEmpty()) {
                targetItem.remove();
                targetItem = null;
            } else if (leftover.getCount() != stack.getCount()) {
                targetItem.setStack(leftover);
            } else {
                ServerPlayerEntity owner = bot.getOnlineOwner();
                if (owner != null) {
                    bot.notifyOwner(owner, "My inventory is full! Use bot.deposit or bot.sort.");
                }
                bot.setTaskMode(TaskMode.STAY);
                bot.setCurrentTaskLabel("Inventory full");
                targetItem = null;
            }
        }
    }

    private ItemEntity findNearestPickupableItem() {
        double radius = SortBotEntity.COLLECT_RADIUS;
        Box box = bot.getBoundingBox().expand(radius, 4.0, radius);
        List<ItemEntity> items = bot.world.getEntitiesByClass(
                ItemEntity.class,
                box,
                e -> e.isAlive()
                        && !e.getStack().isEmpty()
                        && SortBotItemHelper.hasSpaceFor(bot.getBotInventory(), e.getStack())
        );
        return items.stream()
                .min(Comparator.comparingDouble(bot::squaredDistanceTo))
                .orElse(null);
    }
}
