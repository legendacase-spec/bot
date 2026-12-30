package com.sortbot.entity.ai;

import com.sortbot.entity.SortBotEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

public class ProtectOwnerMeleeGoal extends Goal {
    private static final double DETECT_RADIUS = 10.0;
    private static final double LEASH_RADIUS_SQ = 256.0;

    private final SortBotEntity bot;
    private LivingEntity target;
    private int attackCooldown = 0;
    private int scanCooldown = 0;

    public ProtectOwnerMeleeGoal(SortBotEntity bot) {
        this.bot = bot;
        this.setControls(EnumSet.of(Control.MOVE, Control.LOOK));
    }

    @Override
    public boolean canStart() {
        if (!bot.isProtectMode()) {
            return false;
        }
        if (--scanCooldown > 0) {
            return false;
        }
        scanCooldown = 10;

        target = findNearestThreat();
        return target != null;
    }

    @Override
    public boolean shouldContinue() {
        if (!bot.isProtectMode() || target == null || !target.isAlive() || target.world != bot.world) {
            return false;
        }
        ServerPlayerEntity owner = bot.getOnlineOwner();
        if (owner != null && owner.world == bot.world) {
            return owner.squaredDistanceTo(target) <= LEASH_RADIUS_SQ;
        }
        return bot.squaredDistanceTo(target) <= LEASH_RADIUS_SQ;
    }

    @Override
    public void start() {
        attackCooldown = 0;
        bot.setTarget(target);
        bot.setCurrentTaskLabel("Defending owner");
    }

    @Override
    public void stop() {
        target = null;
        bot.setTarget(null);
        bot.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (target == null) {
            return;
        }
        bot.getLookControl().lookAt(target, 30.0F, 30.0F);
        bot.getNavigation().startMovingTo(target, Math.max(1.0, bot.getMoveSpeedMultiplier()));

        if (attackCooldown > 0) {
            attackCooldown--;
        }
        double reachSq = this.getSquaredMaxAttackDistance(target);
        if (bot.squaredDistanceTo(target) <= reachSq && attackCooldown <= 0) {
            attackCooldown = 20;
            bot.swingHand(Hand.MAIN_HAND);
            bot.tryAttack(target);
        }
    }

    private double getSquaredMaxAttackDistance(LivingEntity entity) {
        return bot.getWidth() * 2.0F * bot.getWidth() * 2.0F + entity.getWidth();
    }

    private HostileEntity findNearestThreat() {
        ServerPlayerEntity owner = bot.getOnlineOwner();
        Box searchBox = (owner != null && owner.world == bot.world)
                ? owner.getBoundingBox().expand(DETECT_RADIUS, 4.0, DETECT_RADIUS)
                : bot.getBoundingBox().expand(DETECT_RADIUS, 4.0, DETECT_RADIUS);

        List<HostileEntity> hostiles = bot.world.getEntitiesByClass(
                HostileEntity.class,
                searchBox,
                LivingEntity::isAlive
        );
        return hostiles.stream()
                .min(Comparator.comparingDouble(bot::squaredDistanceTo))
                .orElse(null);
    }
}
