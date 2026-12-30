package com.sortbot.entity.ai;

import com.sortbot.entity.SortBotEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

public class StuckTracker {
    private static final double MIN_PROGRESS_SQ = 0.09;
    private static final int STUCK_REPATH_TICKS = 40;
    private static final double DEFAULT_MAX_TELEPORT = 12.0;

    private Vec3d lastPos = Vec3d.ZERO;
    private int stuckTicks = 0;
    private int repathAttempts = 0;

    public void reset(SortBotEntity bot) {
        this.lastPos = bot.getPos();
        this.stuckTicks = 0;
        this.repathAttempts = 0;
    }

    public boolean tick(SortBotEntity bot, Vec3d anchor, double speed) {
        Vec3d current = bot.getPos();
        if (current.squaredDistanceTo(lastPos) >= MIN_PROGRESS_SQ) {
            lastPos = current;
            stuckTicks = 0;
            repathAttempts = 0;
            return false;
        }

        stuckTicks++;
        if (stuckTicks < STUCK_REPATH_TICKS) {
            return false;
        }

        if (repathAttempts == 0) {
            repathAttempts++;
            stuckTicks = 0;
            bot.getNavigation().stop();
            bot.getNavigation().startMovingTo(anchor.x, anchor.y, anchor.z, speed);
            return false;
        }

        softTeleportToward(bot, anchor, DEFAULT_MAX_TELEPORT);
        reset(bot);
        return true;
    }

    private void softTeleportToward(SortBotEntity bot, Vec3d anchor, double maxDistance) {
        Vec3d from = bot.getPos();
        Vec3d delta = anchor.subtract(from);
        double dist = delta.length();
        Vec3d target = dist > maxDistance
                ? from.add(delta.normalize().multiply(maxDistance))
                : anchor;

        BlockPos base = new BlockPos(target);
        for (int dy = 2; dy >= -2; dy--) {
            BlockPos check = base.up(dy);
            if (bot.world.isAir(check) && bot.world.isAir(check.up())) {
                bot.getNavigation().stop();
                bot.requestTeleport(check.getX() + 0.5, check.getY(), check.getZ() + 0.5);
                return;
            }
        }
        bot.getNavigation().stop();
        bot.requestTeleport(target.x, target.y, target.z);
    }
}
