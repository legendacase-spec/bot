package com.sortbot.entity.ai;

import com.sortbot.entity.SortBotEntity;
import com.sortbot.entity.SortBotEntity.TaskMode;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.EnumSet;

public class FollowOwnerGoal extends Goal {
    private static final double START_DISTANCE_SQ = 16.0;
    private static final double STOP_DISTANCE_SQ = 6.25;

    private final SortBotEntity bot;
    private final StuckTracker stuckTracker = new StuckTracker();
    private ServerPlayerEntity owner;
    private int repathCooldown = 0;

    public FollowOwnerGoal(SortBotEntity bot) {
        this.bot = bot;
        this.setControls(EnumSet.of(Control.MOVE, Control.LOOK));
    }

    @Override
    public boolean canStart() {
        TaskMode mode = bot.getTaskMode();
        if (mode != TaskMode.FOLLOW && mode != TaskMode.COME) {
            return false;
        }
        owner = bot.getOnlineOwner();
        if (owner == null || owner.world != bot.world) {
            return false;
        }
        return bot.squaredDistanceTo(owner) > START_DISTANCE_SQ;
    }

    @Override
    public boolean shouldContinue() {
        TaskMode mode = bot.getTaskMode();
        if (mode != TaskMode.FOLLOW && mode != TaskMode.COME) {
            return false;
        }
        if (owner == null || !owner.isAlive() || owner.world != bot.world) {
            return false;
        }
        return bot.squaredDistanceTo(owner) > STOP_DISTANCE_SQ;
    }

    @Override
    public void start() {
        repathCooldown = 0;
        stuckTracker.reset(bot);
    }

    @Override
    public void stop() {
        bot.getNavigation().stop();
        if (bot.getTaskMode() == TaskMode.COME && owner != null && bot.squaredDistanceTo(owner) <= START_DISTANCE_SQ) {
            bot.setTaskMode(TaskMode.STAY);
            bot.setCurrentTaskLabel("Waiting by owner");
            bot.notifyOwner(owner, "Arrived!");
        }
    }

    @Override
    public void tick() {
        if (owner == null) {
            return;
        }
        bot.getLookControl().lookAt(owner, 10.0F, bot.getLookPitchSpeed());
        double speed = bot.getMoveSpeedMultiplier();
        if (--repathCooldown <= 0) {
            repathCooldown = 10;
            bot.getNavigation().startMovingTo(owner, speed);
        }
        stuckTracker.tick(bot, owner.getPos(), speed);
    }
}
