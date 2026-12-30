package com.sortbot.entity;

import com.sortbot.entity.ai.BringItemsFromHomeGoal;
import com.sortbot.entity.ai.CollectItemsGoal;
import com.sortbot.entity.ai.DepositAndSortGoal;
import com.sortbot.entity.ai.FollowOwnerGoal;
import com.sortbot.entity.ai.ProtectOwnerMeleeGoal;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableText;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.Optional;
import java.util.UUID;

public class SortBotEntity extends PathAwareEntity {
    public enum TaskMode {
        IDLE,
        STAY,
        FOLLOW,
        COME,
        COME_COLLECT,
        COLLECT_NEARBY,
        BRING_ITEMS,
        DEPOSIT,
        SORT,
        CLEAR
    }

    public static final int INVENTORY_SIZE = 27;
    public static final int CHEST_SCAN_RADIUS = 8;
    public static final double COLLECT_RADIUS = 10.0;

    private static final String KEY_OWNER_UUID = "ownerUuid";
    private static final String KEY_HOME_POS = "homePos";
    private static final String KEY_CUSTOM_NAME = "customBotName";
    private static final String KEY_SPEED_TIER = "speedTier";
    private static final String KEY_SILENT = "silent";
    private static final String KEY_AUTO_COLLECT = "autoCollect";
    private static final String KEY_PROTECT_MODE = "protectMode";
    private static final String KEY_TASK_LABEL = "currentTaskLabel";
    private static final String KEY_ITEMS = "Items";

    private static final TrackedData<Optional<UUID>> OWNER_UUID =
            DataTracker.registerData(SortBotEntity.class, TrackedDataHandlerRegistry.OPTIONAL_UUID);
    private static final TrackedData<String> BOT_NAME =
            DataTracker.registerData(SortBotEntity.class, TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<String> TASK_LABEL =
            DataTracker.registerData(SortBotEntity.class, TrackedDataHandlerRegistry.STRING);

    private final SimpleInventory inventory = new SimpleInventory(INVENTORY_SIZE);

    private BlockPos homePos = null;
    private int speedTier = 2;
    private boolean silentMode = false;
    private boolean autoCollect = false;
    private boolean protectMode = false;
    private TaskMode taskMode = TaskMode.FOLLOW;

    private Item requestedBringItem = null;
    private int requestedBringAmount = 0;

    private int particleTicker = 0;

    public SortBotEntity(EntityType<? extends PathAwareEntity> entityType, World world) {
        super(entityType, world);
        this.setCustomNameVisible(true);
        this.setPersistent();
        updateOverheadLabel();
    }

    public static DefaultAttributeContainer.Builder createBotAttributes() {
        return PathAwareEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 40.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.30)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 4.0)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void initDataTracker() {
        super.initDataTracker();
        this.dataTracker.startTracking(OWNER_UUID, Optional.empty());
        this.dataTracker.startTracking(BOT_NAME, "SortBot");
        this.dataTracker.startTracking(TASK_LABEL, "Idle");
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(0, new SwimGoal(this));
        this.goalSelector.add(1, new ProtectOwnerMeleeGoal(this));
        this.goalSelector.add(2, new BringItemsFromHomeGoal(this));
        this.goalSelector.add(3, new DepositAndSortGoal(this));
        this.goalSelector.add(4, new CollectItemsGoal(this));
        this.goalSelector.add(5, new FollowOwnerGoal(this));
        this.goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 8.0F));
        this.goalSelector.add(7, new LookAroundGoal(this));
    }

    @Override
    protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (!this.world.isClient && player instanceof ServerPlayerEntity) {
            UUID owner = getOwnerUuid();
            if (owner == null || !owner.equals(player.getUuid())) {
                return ActionResult.PASS;
            }
            Text title = new TranslatableText("container.sortbot.inventory");
            player.openHandledScreen(new SimpleNamedScreenHandlerFactory(
                    (syncId, playerInv, p) -> GenericContainerScreenHandler.createGeneric9x3(syncId, playerInv, inventory),
                    title
            ));
            return ActionResult.SUCCESS;
        }
        return ActionResult.CONSUME;
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (!this.world.isClient) {
            for (int i = 0; i < inventory.size(); i++) {
                ItemStack stack = inventory.getStack(i);
                if (!stack.isEmpty()) {
                    this.dropStack(stack.copy());
                    inventory.setStack(i, ItemStack.EMPTY);
                }
            }
        }
    }

    @Override
    public void writeCustomDataToTag(CompoundTag tag) {
        super.writeCustomDataToTag(tag);
        UUID owner = getOwnerUuid();
        if (owner != null) {
            tag.putUuid(KEY_OWNER_UUID, owner);
        }
        if (homePos != null) {
            tag.putLong(KEY_HOME_POS, homePos.asLong());
        }
        tag.putString(KEY_CUSTOM_NAME, getCustomBotName());
        tag.putInt(KEY_SPEED_TIER, speedTier);
        tag.putBoolean(KEY_SILENT, silentMode);
        tag.putBoolean(KEY_AUTO_COLLECT, autoCollect);
        tag.putBoolean(KEY_PROTECT_MODE, protectMode);
        tag.putString(KEY_TASK_LABEL, getCurrentTaskLabel());

        ListTag itemsTag = new ListTag();
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isEmpty()) {
                CompoundTag itemTag = new CompoundTag();
                itemTag.putByte("Slot", (byte) i);
                stack.toTag(itemTag);
                itemsTag.add(itemTag);
            }
        }
        tag.put(KEY_ITEMS, itemsTag);
    }

    @Override
    public void readCustomDataFromTag(CompoundTag tag) {
        super.readCustomDataFromTag(tag);
        if (tag.containsUuid(KEY_OWNER_UUID)) {
            setOwnerUuid(tag.getUuid(KEY_OWNER_UUID));
        }
        if (tag.contains(KEY_HOME_POS)) {
            homePos = BlockPos.fromLong(tag.getLong(KEY_HOME_POS));
        } else {
            homePos = null;
        }
        if (tag.contains(KEY_CUSTOM_NAME)) {
            setCustomBotName(tag.getString(KEY_CUSTOM_NAME));
        }
        if (tag.contains(KEY_SPEED_TIER)) {
            setSpeedTier(tag.getInt(KEY_SPEED_TIER));
        }
        silentMode = tag.getBoolean(KEY_SILENT);
        autoCollect = tag.getBoolean(KEY_AUTO_COLLECT);
        protectMode = tag.getBoolean(KEY_PROTECT_MODE);
        if (tag.contains(KEY_TASK_LABEL)) {
            setCurrentTaskLabel(tag.getString(KEY_TASK_LABEL));
        }

        inventory.clear();
        ListTag itemsTag = tag.getList(KEY_ITEMS, 10);
        for (int i = 0; i < itemsTag.size(); i++) {
            CompoundTag itemTag = itemsTag.getCompound(i);
            int slot = itemTag.getByte("Slot") & 255;
            if (slot >= 0 && slot < inventory.size()) {
                inventory.setStack(slot, ItemStack.fromTag(itemTag));
            }
        }
        updateOverheadLabel();
    }

    @Override
    public boolean cannotDespawn() {
        return true;
    }

    public void spawnWorkParticles() {
        if (!(this.world instanceof ServerWorld)) {
            return;
        }
        if (++particleTicker % 8 != 0) {
            return;
        }
        ServerWorld sw = (ServerWorld) this.world;
        sw.spawnParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + 1.2, getZ(), 2, 0.35, 0.25, 0.35, 0.0);
        sw.spawnParticles(ParticleTypes.ENCHANT, getX(), getY() + 1.0, getZ(), 3, 0.3, 0.2, 0.3, 0.05);
    }

    public void notifyOwner(ServerPlayerEntity owner, String message) {
        if (owner == null || silentMode) {
            return;
        }
        owner.sendMessage(new LiteralText("[" + getCustomBotName() + "] " + message), false);
    }

    public ServerPlayerEntity getOnlineOwner() {
        UUID ownerId = getOwnerUuid();
        MinecraftServer server = this.getServer();
        if (ownerId == null || server == null) {
            return null;
        }
        return server.getPlayerManager().getPlayer(ownerId);
    }

    public double getMoveSpeedMultiplier() {
        switch (speedTier) {
            case 1:
                return 0.75;
            case 3:
                return 1.35;
            default:
                return 1.0;
        }
    }

    private void updateOverheadLabel() {
        String label = getCustomBotName() + " [" + getCurrentTaskLabel() + "]";
        this.setCustomName(new LiteralText(label));
        this.setCustomNameVisible(true);
    }

    public SimpleInventory getBotInventory() {
        return inventory;
    }

    public UUID getOwnerUuid() {
        return this.dataTracker.get(OWNER_UUID).orElse(null);
    }

    public void setOwnerUuid(UUID uuid) {
        this.dataTracker.set(OWNER_UUID, Optional.ofNullable(uuid));
    }

    public BlockPos getHomePos() {
        return homePos;
    }

    public void setHomePos(BlockPos homePos) {
        this.homePos = homePos == null ? null : homePos.toImmutable();
    }

    public String getCustomBotName() {
        return this.dataTracker.get(BOT_NAME);
    }

    public void setCustomBotName(String name) {
        this.dataTracker.set(BOT_NAME, name == null || name.isEmpty() ? "SortBot" : name);
        updateOverheadLabel();
    }

    public int getSpeedTier() {
        return speedTier;
    }

    public void setSpeedTier(int tier) {
        this.speedTier = Math.max(1, Math.min(3, tier));
    }

    public boolean isSilentMode() {
        return silentMode;
    }

    public void setSilentMode(boolean silentMode) {
        this.silentMode = silentMode;
    }

    public boolean isAutoCollect() {
        return autoCollect;
    }

    public void setAutoCollect(boolean autoCollect) {
        this.autoCollect = autoCollect;
    }

    public boolean isProtectMode() {
        return protectMode;
    }

    public void setProtectMode(boolean protectMode) {
        this.protectMode = protectMode;
    }

    public String getCurrentTaskLabel() {
        return this.dataTracker.get(TASK_LABEL);
    }

    public void setCurrentTaskLabel(String label) {
        this.dataTracker.set(TASK_LABEL, label == null ? "Idle" : label);
        updateOverheadLabel();
    }

    public TaskMode getTaskMode() {
        return taskMode;
    }

    public void setTaskMode(TaskMode taskMode) {
        this.taskMode = taskMode;
    }

    public void startBringRequest(Item item, int amount) {
        this.requestedBringItem = item;
        this.requestedBringAmount = amount;
        this.taskMode = TaskMode.BRING_ITEMS;
        setCurrentTaskLabel("Fetching items");
    }

    public Item getRequestedBringItem() {
        return requestedBringItem;
    }

    public int getRequestedBringAmount() {
        return requestedBringAmount;
    }

    public void clearBringRequest() {
        this.requestedBringItem = null;
        this.requestedBringAmount = 0;
    }
}
