package com.sortbot.state;

import com.sortbot.util.SortBotItemHelper;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.LockableContainerBlockEntity;
import net.minecraft.block.enums.ChestType;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.PersistentState;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public class ChestCategoryState extends PersistentState {
    public static final String STATE_ID = "sortbot_chest_categories";
    private static final String KEY_ENTRIES = "entries";
    private static final String KEY_DIM = "dim";
    private static final String KEY_POS = "pos";
    private static final String KEY_CATEGORY = "category";

    private final Map<String, Map<Long, ChestCategory>> byDimension = new HashMap<>();

    public ChestCategoryState() {
        super(STATE_ID);
    }

    public static ChestCategoryState get(MinecraftServer server) {
        ServerWorld overworld = server.getWorld(World.OVERWORLD);
        if (overworld == null) {
            throw new IllegalStateException("Overworld is not available for SortBot persistent state.");
        }
        return overworld.getPersistentStateManager().getOrCreate(ChestCategoryState::new, STATE_ID);
    }

    @Override
    public void fromTag(CompoundTag tag) {
        byDimension.clear();
        ListTag entries = tag.getList(KEY_ENTRIES, 10);
        for (int i = 0; i < entries.size(); i++) {
            CompoundTag entry = entries.getCompound(i);
            String dim = entry.getString(KEY_DIM);
            long posLong = entry.getLong(KEY_POS);
            Optional<ChestCategory> cat = ChestCategory.fromString(entry.getString(KEY_CATEGORY));
            if (!dim.isEmpty() && cat.isPresent()) {
                byDimension.computeIfAbsent(dim, k -> new HashMap<>()).put(posLong, cat.get());
            }
        }
    }

    @Override
    public CompoundTag toTag(CompoundTag tag) {
        ListTag entries = new ListTag();
        for (Map.Entry<String, Map<Long, ChestCategory>> dimEntry : byDimension.entrySet()) {
            String dim = dimEntry.getKey();
            for (Map.Entry<Long, ChestCategory> posEntry : dimEntry.getValue().entrySet()) {
                CompoundTag entry = new CompoundTag();
                entry.putString(KEY_DIM, dim);
                entry.putLong(KEY_POS, posEntry.getKey());
                entry.putString(KEY_CATEGORY, posEntry.getValue().getId());
                entries.add(entry);
            }
        }
        tag.put(KEY_ENTRIES, entries);
        return tag;
    }

    public void setCategory(World world, BlockPos pos, ChestCategory category) {
        String dim = dimensionKey(world);
        BlockPos canonical = getCanonicalChestPos(world, pos);
        Map<Long, ChestCategory> map = byDimension.computeIfAbsent(dim, k -> new HashMap<>());
        map.put(canonical.asLong(), category);
        markDirty();
    }

    public Optional<ChestCategory> getCategory(World world, BlockPos pos) {
        String dim = dimensionKey(world);
        Map<Long, ChestCategory> map = byDimension.get(dim);
        if (map == null) {
            return Optional.empty();
        }
        BlockPos canonical = getCanonicalChestPos(world, pos);
        ChestCategory direct = map.get(canonical.asLong());
        if (direct != null) {
            return Optional.of(direct);
        }
        return Optional.ofNullable(map.get(pos.asLong()));
    }

    public void removeCategory(World world, BlockPos pos) {
        String dim = dimensionKey(world);
        Map<Long, ChestCategory> map = byDimension.get(dim);
        if (map == null) {
            return;
        }
        BlockPos canonical = getCanonicalChestPos(world, pos);
        boolean removed = map.remove(canonical.asLong()) != null | map.remove(pos.asLong()) != null;
        if (removed) {
            markDirty();
        }
    }

    public static String dimensionKey(World world) {
        return world.getRegistryKey().getValue().toString();
    }

    public static Optional<BlockPos> raycastChest(ServerPlayerEntity player, double maxDistance) {
        Vec3d start = player.getCameraPosVec(1.0F);
        Vec3d look = player.getRotationVec(1.0F);
        Vec3d end = start.add(look.multiply(maxDistance));
        RaycastContext context = new RaycastContext(
                start,
                end,
                RaycastContext.ShapeType.OUTLINE,
                RaycastContext.FluidHandling.NONE,
                player
        );
        BlockHitResult hit = player.world.raycast(context);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return Optional.empty();
        }
        BlockPos pos = hit.getBlockPos();
        BlockState state = player.world.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock) {
            return Optional.of(getCanonicalChestPos(player.world, pos));
        }
        return Optional.empty();
    }

    public static BlockPos getCanonicalChestPos(World world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (!(state.getBlock() instanceof ChestBlock)) {
            return pos.toImmutable();
        }
        ChestType type = state.get(ChestBlock.CHEST_TYPE);
        if (type == ChestType.SINGLE) {
            return pos.toImmutable();
        }
        Direction otherDir = ChestBlock.getFacing(state);
        BlockPos otherPos = pos.offset(otherDir);
        if (world.getBlockState(otherPos).getBlock() instanceof ChestBlock) {
            return pos.asLong() <= otherPos.asLong() ? pos.toImmutable() : otherPos.toImmutable();
        }
        return pos.toImmutable();
    }

    public static Inventory getChestInventory(ServerWorld world, BlockPos pos, ServerPlayerEntity owner) {
        if (!world.isChunkLoaded(pos)) {
            return null;
        }
        BlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        if (!(block instanceof ChestBlock)) {
            return null;
        }
        BlockEntity be = world.getBlockEntity(pos);
        if (be instanceof LockableContainerBlockEntity && owner != null) {
            if (!((LockableContainerBlockEntity) be).checkUnlocked(owner)) {
                return null;
            }
        }
        return ChestBlock.getInventory((ChestBlock) block, state, world, pos, true);
    }

    public List<ChestTarget> findChestsNearHome(ServerWorld world, BlockPos homePos, int radius, ServerPlayerEntity owner) {
        List<ChestTarget> results = new ArrayList<>();
        if (homePos == null) {
            return results;
        }
        Set<Long> visited = new HashSet<>();
        BlockPos.Mutable mutable = new BlockPos.Mutable();

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    mutable.set(homePos.getX() + dx, homePos.getY() + dy, homePos.getZ() + dz);
                    if (!world.isChunkLoaded(mutable)) {
                        continue;
                    }
                    BlockState state = world.getBlockState(mutable);
                    if (!(state.getBlock() instanceof ChestBlock)) {
                        continue;
                    }
                    BlockPos canonical = getCanonicalChestPos(world, mutable);
                    if (!visited.add(canonical.asLong())) {
                        continue;
                    }
                    Inventory inv = getChestInventory(world, canonical, owner);
                    if (inv == null) {
                        continue;
                    }
                    ChestCategory category = getCategory(world, canonical).orElse(null);
                    results.add(new ChestTarget(canonical, inv, category));
                }
            }
        }
        return results;
    }

    public Optional<ChestTarget> resolveBestChest(List<ChestTarget> chests, ItemStack stack) {
        if (chests.isEmpty() || stack.isEmpty()) {
            return Optional.empty();
        }
        ChestCategory desired = SortBotItemHelper.inferCategory(stack);

        for (ChestTarget target : chests) {
            if (target.category == desired && SortBotItemHelper.hasSpaceFor(target.inventory, stack)) {
                return Optional.of(target);
            }
        }
        for (ChestTarget target : chests) {
            if (SortBotItemHelper.containsSameItem(target.inventory, stack)
                    && SortBotItemHelper.hasSpaceFor(target.inventory, stack)) {
                return Optional.of(target);
            }
        }
        for (ChestTarget target : chests) {
            if (target.category == ChestCategory.MISC && SortBotItemHelper.hasSpaceFor(target.inventory, stack)) {
                return Optional.of(target);
            }
        }
        for (ChestTarget target : chests) {
            if (SortBotItemHelper.hasSpaceFor(target.inventory, stack)) {
                return Optional.of(target);
            }
        }
        return Optional.empty();
    }

    public static class ChestTarget {
        public final BlockPos pos;
        public final Inventory inventory;
        public final ChestCategory category;

        public ChestTarget(BlockPos pos, Inventory inventory, ChestCategory category) {
            this.pos = pos;
            this.inventory = inventory;
            this.category = category;
        }
    }
}
