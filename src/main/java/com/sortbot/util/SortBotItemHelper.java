package com.sortbot.util;

import com.sortbot.state.ChestCategory;
import com.sortbot.state.ChestCategoryState.ChestTarget;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.BlockItem;
import net.minecraft.item.BowItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.ShieldItem;
import net.minecraft.item.SwordItem;
import net.minecraft.item.ToolItem;
import net.minecraft.item.TridentItem;
import net.minecraft.util.Identifier;
import net.minecraft.util.registry.Registry;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;

public final class SortBotItemHelper {
    private SortBotItemHelper() {
    }

    public static String normalizeItemQuery(String raw) {
        if (raw == null) {
            return "";
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        normalized = normalized.replace(' ', '_').replace('-', '_');
        while (normalized.contains("__")) {
            normalized = normalized.replace("__", "_");
        }
        return normalized;
    }

    public static Optional<Item> resolveItem(String rawQuery) {
        String query = normalizeItemQuery(rawQuery);
        if (query.isEmpty()) {
            return Optional.empty();
        }

        Identifier directId = query.contains(":")
                ? Identifier.tryParse(query)
                : new Identifier("minecraft", query);
        if (directId != null && Registry.ITEM.containsId(directId)) {
            return Optional.of(Registry.ITEM.get(directId));
        }

        for (Identifier id : Registry.ITEM.getIds()) {
            if (id.getPath().equals(query)) {
                return Optional.of(Registry.ITEM.get(id));
            }
        }
        return Optional.empty();
    }

    public static ChestCategory inferCategory(ItemStack stack) {
        if (stack.isEmpty()) {
            return ChestCategory.MISC;
        }
        Item item = stack.getItem();

        if (item.isFood()) {
            return ChestCategory.FOOD;
        }
        if (item instanceof SwordItem
                || item instanceof ArmorItem
                || item instanceof ShieldItem
                || item instanceof BowItem
                || item instanceof CrossbowItem
                || item instanceof TridentItem
                || item == Items.ARROW
                || item == Items.SPECTRAL_ARROW
                || item == Items.TIPPED_ARROW) {
            return ChestCategory.COMBAT;
        }
        if (item instanceof ToolItem
                || item == Items.SHEARS
                || item == Items.FLINT_AND_STEEL
                || item == Items.FISHING_ROD
                || item == Items.COMPASS
                || item == Items.CLOCK) {
            return ChestCategory.TOOLS;
        }
        if (item == Items.DIAMOND
                || item == Items.EMERALD
                || item == Items.GOLD_INGOT
                || item == Items.GOLD_NUGGET
                || item == Items.IRON_INGOT
                || item == Items.IRON_NUGGET
                || item == Items.NETHERITE_INGOT
                || item == Items.NETHERITE_SCRAP
                || item == Items.LAPIS_LAZULI
                || item == Items.REDSTONE
                || item == Items.QUARTZ
                || item == Items.DIAMOND_BLOCK
                || item == Items.EMERALD_BLOCK
                || item == Items.GOLD_BLOCK
                || item == Items.IRON_BLOCK
                || item == Items.NETHERITE_BLOCK
                || item == Items.ANCIENT_DEBRIS
                || item == Items.ENCHANTED_GOLDEN_APPLE
                || item == Items.TOTEM_OF_UNDYING
                || item == Items.NETHER_STAR
                || item == Items.ENDER_PEARL
                || item == Items.BLAZE_ROD) {
            return ChestCategory.VALUABLES;
        }
        if (item instanceof BlockItem) {
            return ChestCategory.BLOCKS;
        }
        return ChestCategory.MISC;
    }

    public static boolean canStackTogether(ItemStack a, ItemStack b) {
        if (a.isEmpty() || b.isEmpty()) {
            return false;
        }
        return ItemStack.areItemsEqual(a, b) && ItemStack.areTagsEqual(a, b);
    }

    public static boolean containsSameItem(Inventory inventory, ItemStack probe) {
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack slot = inventory.getStack(i);
            if (!slot.isEmpty() && slot.getItem() == probe.getItem()) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasSpaceFor(Inventory inventory, ItemStack stack) {
        return getAvailableSpace(inventory, stack) > 0;
    }

    public static int getAvailableSpace(Inventory inventory, ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        int maxStack = Math.min(stack.getMaxCount(), inventory.getMaxCountPerStack());
        int space = 0;
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack existing = inventory.getStack(i);
            if (existing.isEmpty()) {
                space += maxStack;
            } else if (canStackTogether(existing, stack)) {
                space += Math.max(0, maxStack - existing.getCount());
            }
        }
        return space;
    }

    public static int countMatching(List<ChestTarget> sources, Predicate<ItemStack> matcher) {
        int total = 0;
        for (ChestTarget target : sources) {
            total += countMatching(target.inventory, matcher);
        }
        return total;
    }

    public static int countMatching(Inventory inventory, Predicate<ItemStack> matcher) {
        int total = 0;
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isEmpty() && matcher.test(stack)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    public static ItemStack insertInto(Inventory target, ItemStack stack) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack remaining = stack.copy();
        int maxStack = Math.min(remaining.getMaxCount(), target.getMaxCountPerStack());
        boolean changed = false;

        for (int i = 0; i < target.size() && !remaining.isEmpty(); i++) {
            ItemStack existing = target.getStack(i);
            if (!existing.isEmpty() && canStackTogether(existing, remaining) && existing.getCount() < maxStack) {
                int move = Math.min(remaining.getCount(), maxStack - existing.getCount());
                existing.increment(move);
                remaining.decrement(move);
                target.setStack(i, existing);
                changed = true;
            }
        }

        for (int i = 0; i < target.size() && !remaining.isEmpty(); i++) {
            ItemStack existing = target.getStack(i);
            if (existing.isEmpty()) {
                int move = Math.min(remaining.getCount(), maxStack);
                ItemStack placed = remaining.split(move);
                target.setStack(i, placed);
                changed = true;
            }
        }

        if (changed) {
            target.markDirty();
        }
        return remaining;
    }

    public static int extractExact(
            List<ChestTarget> sources,
            Item targetItem,
            int requestedAmount,
            SimpleInventory destination
    ) {
        if (requestedAmount <= 0 || sources.isEmpty()) {
            return 0;
        }
        ItemStack probe = new ItemStack(targetItem);
        int freeSpace = getAvailableSpace(destination, probe);
        int available = countMatching(sources, s -> s.getItem() == targetItem);
        int targetTransfer = Math.min(requestedAmount, Math.min(freeSpace, available));

        if (targetTransfer <= 0) {
            return 0;
        }

        int moved = 0;
        for (ChestTarget source : sources) {
            if (moved >= targetTransfer) {
                break;
            }
            Inventory inv = source.inventory;
            boolean dirty = false;
            for (int i = 0; i < inv.size() && moved < targetTransfer; i++) {
                ItemStack slot = inv.getStack(i);
                if (slot.isEmpty() || slot.getItem() != targetItem) {
                    continue;
                }
                int take = Math.min(slot.getCount(), targetTransfer - moved);
                ItemStack extracted = slot.copy();
                extracted.setCount(take);

                if (getAvailableSpace(destination, extracted) < take) {
                    continue;
                }
                ItemStack leftover = insertInto(destination, extracted);
                int actuallyInserted = take - leftover.getCount();
                if (actuallyInserted > 0) {
                    slot.decrement(actuallyInserted);
                    if (slot.isEmpty()) {
                        inv.setStack(i, ItemStack.EMPTY);
                    } else {
                        inv.setStack(i, slot);
                    }
                    moved += actuallyInserted;
                    dirty = true;
                }
            }
            if (dirty) {
                inv.markDirty();
            }
        }
        return moved;
    }

    public static boolean isInventoryEmpty(Inventory inv) {
        for (int i = 0; i < inv.size(); i++) {
            if (!inv.getStack(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    public static int countUsedSlots(Inventory inv) {
        int used = 0;
        for (int i = 0; i < inv.size(); i++) {
            if (!inv.getStack(i).isEmpty()) {
                used++;
            }
        }
        return used;
    }

    public static String summarizeInventory(Inventory inv) {
        StringBuilder sb = new StringBuilder();
        int entries = 0;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getStack(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (entries > 0) {
                sb.append(", ");
            }
            if (entries >= 10) {
                sb.append("...");
                break;
            }
            sb.append(stack.getCount()).append("x ").append(stack.getName().getString());
            entries++;
        }
        return entries == 0 ? "empty" : sb.toString();
    }
}
