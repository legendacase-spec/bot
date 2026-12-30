package com.sortbot.command;

import com.sortbot.SortBotEntities;
import com.sortbot.entity.SortBotEntity;
import com.sortbot.entity.SortBotEntity.TaskMode;
import com.sortbot.state.ChestCategory;
import com.sortbot.state.ChestCategoryState;
import com.sortbot.util.SortBotItemHelper;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.LiteralText;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.registry.Registry;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

public final class SortBotCommandHandler {
    private SortBotCommandHandler() {
    }

    public static boolean isBotCommand(String rawMessage) {
        if (rawMessage == null) {
            return false;
        }
        String trimmed = rawMessage.trim().toLowerCase(Locale.ROOT);
        return trimmed.startsWith("bot.");
    }

    public static void handle(ServerPlayerEntity player, String rawMessage) {
        if (!isBotCommand(rawMessage) || player == null || player.world.isClient) {
            return;
        }
        String body = rawMessage.trim().substring(4).trim();
        if (body.isEmpty() || body.equalsIgnoreCase("help")) {
            sendHelp(player);
            return;
        }

        String lower = body.toLowerCase(Locale.ROOT);
        String[] parts = body.split("\\s+");
        String cmd = parts[0].toLowerCase(Locale.ROOT);

        if (cmd.equals("spawn")) {
            handleSpawn(player);
            return;
        }
        if (cmd.equals("setchest")) {
            handleSetChest(player, parts);
            return;
        }

        SortBotEntity bot = findOwnedBot(player.getServer(), player.getUuid());
        if (bot == null) {
            return;
        }
        if (!player.getUuid().equals(bot.getOwnerUuid())) {
            return;
        }

        switch (cmd) {
            case "home":
                handleHome(player, bot);
                break;
            case "come":
                if (parts.length >= 2 && parts[1].equalsIgnoreCase("collect")) {
                    handleComeCollect(player, bot);
                } else {
                    bot.setTaskMode(TaskMode.COME);
                    bot.setCurrentTaskLabel("Coming to owner");
                    bot.notifyOwner(player, "On my way!");
                }
                break;
            case "collect":
                if (lower.equals("collect nearby") || parts.length == 1) {
                    bot.setTaskMode(TaskMode.COLLECT_NEARBY);
                    bot.setCurrentTaskLabel("Collecting nearby");
                    bot.notifyOwner(player, "Sweeping nearby items.");
                } else {
                    bot.notifyOwner(player, "Usage: bot.collect nearby");
                }
                break;
            case "bring":
                handleBring(player, bot, parts);
                break;
            case "sort":
                handleHomeTask(player, bot, TaskMode.SORT, "Sorting chests");
                break;
            case "deposit":
                handleHomeTask(player, bot, TaskMode.DEPOSIT, "Depositing items");
                break;
            case "clear":
                handleHomeTask(player, bot, TaskMode.CLEAR, "Clearing inventory");
                break;
            case "inventory":
                bot.notifyOwner(player, "Inventory (" + SortBotItemHelper.countUsedSlots(bot.getBotInventory())
                        + "/27): " + SortBotItemHelper.summarizeInventory(bot.getBotInventory()));
                break;
            case "follow":
                bot.setTaskMode(TaskMode.FOLLOW);
                bot.setCurrentTaskLabel("Following owner");
                bot.notifyOwner(player, "Following you.");
                break;
            case "stay":
                bot.setTaskMode(TaskMode.STAY);
                bot.getNavigation().stop();
                bot.setCurrentTaskLabel("Staying");
                bot.notifyOwner(player, "Staying here.");
                break;
            case "recall":
                handleRecall(player, bot);
                break;
            case "speed":
                handleSpeed(player, bot, parts);
                break;
            case "status":
                sendStatus(player, bot);
                break;
            case "name":
                handleName(player, bot, body);
                break;
            case "silent":
                bot.setSilentMode(true);
                player.sendMessage(new LiteralText("[SortBot] Silent mode enabled."), false);
                break;
            case "talk":
                bot.setSilentMode(false);
                bot.notifyOwner(player, "Voice feedback enabled.");
                break;
            case "autocollect":
                handleToggle(player, bot, parts, true);
                break;
            case "protect":
                handleToggle(player, bot, parts, false);
                break;
            default:
                bot.notifyOwner(player, "Unknown command. Type bot.help for a list.");
                break;
        }
    }

    private static void handleSpawn(ServerPlayerEntity player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        SortBotEntity existing = findOwnedBot(server, player.getUuid());
        if (existing != null) {
            existing.notifyOwner(player, "You already have a SortBot! Use bot.recall to summon it.");
            return;
        }

        ServerWorld world = player.getServerWorld();
        SortBotEntity bot = SortBotEntities.SORT_BOT.create(world);
        if (bot == null) {
            player.sendMessage(new LiteralText("[SortBot] Failed to spawn bot entity."), false);
            return;
        }
        bot.refreshPositionAndAngles(
                player.getX() + 1.0,
                player.getY(),
                player.getZ(),
                player.yaw,
                0.0F
        );
        bot.setOwnerUuid(player.getUuid());
        bot.setCustomBotName("SortBot");
        bot.setTaskMode(TaskMode.FOLLOW);
        bot.setCurrentTaskLabel("Following owner");
        world.spawnEntity(bot);
        bot.notifyOwner(player, "Spawned! Use bot.home to set your storage home.");
    }

    private static void handleHome(ServerPlayerEntity player, SortBotEntity bot) {
        BlockPos pos = player.getBlockPos().toImmutable();
        bot.setHomePos(pos);
        bot.notifyOwner(player, "Home set to " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ".");
    }

    private static void handleComeCollect(ServerPlayerEntity player, SortBotEntity bot) {
        if (bot.getHomePos() == null) {
            bot.notifyOwner(player, "No home set! Stand near your chests and run bot.home first.");
            return;
        }
        bot.setTaskMode(TaskMode.COME_COLLECT);
        bot.setCurrentTaskLabel("Come & collect");
        bot.notifyOwner(player, "Coming to take items, then returning home to sort.");
    }

    private static void handleHomeTask(ServerPlayerEntity player, SortBotEntity bot, TaskMode mode, String label) {
        if (bot.getHomePos() == null) {
            bot.notifyOwner(player, "No home set! Use bot.home near your chests first.");
            return;
        }
        bot.setTaskMode(mode);
        bot.setCurrentTaskLabel(label);
        bot.notifyOwner(player, label + "...");
    }

    private static void handleBring(ServerPlayerEntity player, SortBotEntity bot, String[] parts) {
        if (bot.getHomePos() == null) {
            bot.notifyOwner(player, "No home set! Use bot.home near your chests first.");
            return;
        }
        if (parts.length < 3) {
            bot.notifyOwner(player, "Usage: bot.bring <amount> <item>");
            return;
        }
        int amount;
        try {
            amount = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            bot.notifyOwner(player, "Invalid amount: " + parts[1]);
            return;
        }
        if (amount <= 0 || amount > 1728) {
            bot.notifyOwner(player, "Amount must be between 1 and 1728.");
            return;
        }
        StringBuilder itemBuilder = new StringBuilder();
        for (int i = 2; i < parts.length; i++) {
            if (i > 2) {
                itemBuilder.append(' ');
            }
            itemBuilder.append(parts[i]);
        }
        Optional<Item> resolved = SortBotItemHelper.resolveItem(itemBuilder.toString());
        if (!resolved.isPresent()) {
            bot.notifyOwner(player, "Unknown item: " + itemBuilder);
            return;
        }
        Item item = resolved.get();
        bot.startBringRequest(item, amount);
        bot.notifyOwner(player, "Fetching up to " + amount + "x "
                + Registry.ITEM.getId(item).getPath() + " from home.");
    }

    private static void handleRecall(ServerPlayerEntity player, SortBotEntity bot) {
        ServerWorld targetWorld = player.getServerWorld();
        if (bot.world != targetWorld) {
            Entity moved = bot.moveToWorld(targetWorld);
            if (moved instanceof SortBotEntity) {
                SortBotEntity movedBot = (SortBotEntity) moved;
                movedBot.requestTeleport(player.getX() + 1.0, player.getY(), player.getZ());
                movedBot.setTaskMode(TaskMode.FOLLOW);
                movedBot.setCurrentTaskLabel("Following owner");
                movedBot.notifyOwner(player, "Recalled across dimensions!");
            }
            return;
        }
        bot.getNavigation().stop();
        bot.requestTeleport(player.getX() + 1.0, player.getY(), player.getZ());
        bot.setTaskMode(TaskMode.FOLLOW);
        bot.setCurrentTaskLabel("Following owner");
        bot.notifyOwner(player, "Recalled to your side.");
    }

    private static void handleSpeed(ServerPlayerEntity player, SortBotEntity bot, String[] parts) {
        if (parts.length < 2) {
            bot.notifyOwner(player, "Usage: bot.speed <1|2|3> (current: " + bot.getSpeedTier() + ")");
            return;
        }
        int tier;
        try {
            tier = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            bot.notifyOwner(player, "Speed tier must be 1, 2, or 3.");
            return;
        }
        if (tier < 1 || tier > 3) {
            bot.notifyOwner(player, "Speed tier must be 1 (slow), 2 (normal), or 3 (fast).");
            return;
        }
        bot.setSpeedTier(tier);
        String label = tier == 1 ? "slow" : (tier == 2 ? "normal" : "fast");
        bot.notifyOwner(player, "Speed set to tier " + tier + " (" + label + ").");
    }

    private static void handleName(ServerPlayerEntity player, SortBotEntity bot, String body) {
        int space = body.indexOf(' ');
        if (space < 0 || body.substring(space).trim().isEmpty()) {
            bot.notifyOwner(player, "Usage: bot.name <text>");
            return;
        }
        String newName = body.substring(space + 1).trim();
        if (newName.length() > 32) {
            newName = newName.substring(0, 32);
        }
        bot.setCustomBotName(newName);
        bot.notifyOwner(player, "Renamed to " + newName + ".");
    }

    private static void handleToggle(ServerPlayerEntity player, SortBotEntity bot, String[] parts, boolean isAutoCollect) {
        if (parts.length < 2 || (!parts[1].equalsIgnoreCase("on") && !parts[1].equalsIgnoreCase("off"))) {
            String cmd = isAutoCollect ? "autocollect" : "protect";
            bot.notifyOwner(player, "Usage: bot." + cmd + " <on|off>");
            return;
        }
        boolean enabled = parts[1].equalsIgnoreCase("on");
        if (isAutoCollect) {
            bot.setAutoCollect(enabled);
            bot.notifyOwner(player, "Auto-collect turned " + (enabled ? "ON." : "OFF."));
        } else {
            bot.setProtectMode(enabled);
            bot.notifyOwner(player, "Protect mode turned " + (enabled ? "ON." : "OFF."));
        }
    }

    private static void handleSetChest(ServerPlayerEntity player, String[] parts) {
        if (parts.length < 2) {
            player.sendMessage(new LiteralText("[SortBot] Usage: bot.setchest <" + ChestCategory.validList() + ">"), false);
            return;
        }
        Optional<ChestCategory> cat = ChestCategory.fromString(parts[1]);
        if (!cat.isPresent()) {
            player.sendMessage(new LiteralText("[SortBot] Invalid category. Valid: " + ChestCategory.validList()), false);
            return;
        }
        Optional<BlockPos> chestPos = ChestCategoryState.raycastChest(player, 6.0);
        if (!chestPos.isPresent()) {
            player.sendMessage(new LiteralText("[SortBot] Look directly at a chest within 6 blocks."), false);
            return;
        }
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        ChestCategoryState state = ChestCategoryState.get(server);
        state.setCategory(player.world, chestPos.get(), cat.get());
        BlockPos p = chestPos.get();
        player.sendMessage(new LiteralText("[SortBot] Chest at "
                + p.getX() + "," + p.getY() + "," + p.getZ()
                + " set to category: " + cat.get().getId() + "."), false);
    }

    private static void sendStatus(ServerPlayerEntity player, SortBotEntity bot) {
        BlockPos home = bot.getHomePos();
        String homeStr = home == null ? "unset" : (home.getX() + "," + home.getY() + "," + home.getZ());
        String msg = String.format(
                "%s | Task: %s | Home: %s | Speed: %d | Inv: %d/27 | AutoCollect: %s | Protect: %s | Silent: %s",
                bot.getCustomBotName(),
                bot.getCurrentTaskLabel(),
                homeStr,
                bot.getSpeedTier(),
                SortBotItemHelper.countUsedSlots(bot.getBotInventory()),
                bot.isAutoCollect() ? "on" : "off",
                bot.isProtectMode() ? "on" : "off",
                bot.isSilentMode() ? "on" : "off"
        );
        player.sendMessage(new LiteralText("[SortBot] " + msg), false);
    }

    private static void sendHelp(ServerPlayerEntity player) {
        player.sendMessage(new LiteralText(
                "[SortBot] Commands: spawn, home, come, come collect, collect nearby, bring <amt> <item>, "
                        + "sort, deposit, inventory, clear, follow, stay, recall, speed <1|2|3>, "
                        + "status, name <text>, silent, talk, autocollect <on|off>, protect <on|off>, "
                        + "setchest <tools|blocks|food|valuables|combat|misc>"
        ), false);
    }

    /**
     * In Yarn 1.16.5, ServerWorld#getEntitiesByType returns List<Entity>.
     */
    public static SortBotEntity findOwnedBot(MinecraftServer server, UUID ownerUuid) {
        if (server == null || ownerUuid == null) {
            return null;
        }
        for (ServerWorld world : server.getWorlds()) {
            List<Entity> matches = world.getEntitiesByType(
                    SortBotEntities.SORT_BOT,
                    e -> e instanceof SortBotEntity
                            && e.isAlive()
                            && ownerUuid.equals(((SortBotEntity) e).getOwnerUuid())
            );
            if (!matches.isEmpty()) {
                return (SortBotEntity) matches.get(0);
            }
        }
        return null;
    }
}
