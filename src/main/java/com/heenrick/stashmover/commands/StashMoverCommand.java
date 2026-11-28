package com.heenrick.stashmover.commands;

import com.heenrick.stashmover.modules.StashMover;
import com.heenrick.stashmover.util.Area;
import com.heenrick.stashmover.util.StashContainer;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import meteordevelopment.meteorclient.commands.Command;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.ArrayList;
import java.util.List;

/**
 * Chat command: type {@code .stashmover help} in game.
 */
public class StashMoverCommand extends Command {
    public StashMoverCommand() {
        super("stashmover", "Set up and control the 6b6t stash mover.", "sm");
    }

    private static StashMover m() {
        return Modules.get().get(StashMover.class);
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.executes(_ -> help());
        builder.then(literal("help").executes(_ -> help()));

        // Areas
        builder.then(literal("pickup")
            .then(corner("pos1", true, true))
            .then(corner("pos2", true, false)));
        builder.then(literal("dropoff")
            .then(corner("pos1", false, true))
            .then(corner("pos2", false, false)));

        // Ender chests
        builder.then(literal("echest")
            .then(literal("pickup").executes(_ -> setEchest(true)))
            .then(literal("dropoff").executes(_ -> setEchest(false)))
            .then(literal("auto").executes(_ -> {
                m().pickupEchest.set(BlockPos.ZERO);
                m().dropoffEchest.set(BlockPos.ZERO);
                info("Ender chests will be found automatically.");
                return SINGLE_SUCCESS;
            })));

        // Filter
        builder.then(literal("filter")
            .then(literal("add").executes(_ -> filterHand(true)))
            .then(literal("remove").executes(_ -> filterHand(false)))
            .then(literal("clear").executes(_ -> {
                m().filterItems.set(new ArrayList<>());
                info("Filter list cleared.");
                return SINGLE_SUCCESS;
            }))
            .then(literal("list").executes(_ -> filterList()))
            .then(literal("everything").executes(_ -> filterMode(StashMover.FilterMode.Everything)))
            .then(literal("whitelist").executes(_ -> filterMode(StashMover.FilterMode.Whitelist)))
            .then(literal("blacklist").executes(_ -> filterMode(StashMover.FilterMode.Blacklist)))
            .then(literal("shulkers").executes(_ -> filterMode(StashMover.FilterMode.ShulkersOnly))));

        // Scan / status / control
        builder.then(literal("scan")
            .executes(_ -> scan(true))
            .then(literal("pickup").executes(_ -> scan(true)))
            .then(literal("dropoff").executes(_ -> scan(false))));
        builder.then(literal("status").executes(_ -> {
            StashMover m = m();
            info("Bot is " + (m.isActive() ? "ON" : "OFF") + ". " + m.status());
            info("Pickup: " + (m.pickupArea().isSet() ? m.pickupArea() : "not set"));
            info("Dropoff: " + (m.dropoffArea().isSet() ? m.dropoffArea() : "not set"));
            return SINGLE_SUCCESS;
        }));
        builder.then(literal("start").executes(_ -> {
            if (!m().isActive()) m().toggle();
            return SINGLE_SUCCESS;
        }));
        builder.then(literal("stop").executes(_ -> {
            if (m().isActive()) m().toggle();
            return SINGLE_SUCCESS;
        }));
        builder.then(literal("reset").executes(_ -> {
            m().shared().reset();
            info("Forgot all claimed / empty / sorted containers. Everything will be checked again.");
            return SINGLE_SUCCESS;
        }));
    }

    private LiteralArgumentBuilder<ClientSuggestionProvider> corner(String name, boolean pickup, boolean first) {
        return literal(name)
            .executes(_ -> setCorner(pickup, first, mc.player.blockPosition()))
            .then(argument("x", IntegerArgumentType.integer())
                .then(argument("y", IntegerArgumentType.integer())
                    .then(argument("z", IntegerArgumentType.integer())
                        .executes(ctx -> setCorner(pickup, first, readPos(ctx))))));
    }

    private static BlockPos readPos(CommandContext<ClientSuggestionProvider> ctx) {
        return new BlockPos(
            IntegerArgumentType.getInteger(ctx, "x"),
            IntegerArgumentType.getInteger(ctx, "y"),
            IntegerArgumentType.getInteger(ctx, "z"));
    }

    private int setCorner(boolean pickup, boolean first, BlockPos pos) {
        StashMover m = m();
        Setting<BlockPos> s = pickup ? (first ? m.pickupPos1 : m.pickupPos2) : (first ? m.dropoffPos1 : m.dropoffPos2);
        s.set(pos.immutable());
        Area area = pickup ? m.pickupArea() : m.dropoffArea();
        info("%s corner %d set to %d, %d, %d.", pickup ? "Pickup" : "Dropoff", first ? 1 : 2, pos.getX(), pos.getY(), pos.getZ());
        if (area.isSet()) info("%s area is now %s (%d blocks).", pickup ? "Pickup" : "Dropoff", area, area.volume());
        return SINGLE_SUCCESS;
    }

    private int setEchest(boolean pickup) {
        HitResult hit = mc.hitResult;
        if (!(hit instanceof BlockHitResult bhr) || hit.getType() != HitResult.Type.BLOCK
            || !(mc.level.getBlockState(bhr.getBlockPos()).getBlock() instanceof EnderChestBlock)) {
            error("Look at an ender chest first (crosshair on it), then run this again.");
            return SINGLE_SUCCESS;
        }
        BlockPos pos = bhr.getBlockPos().immutable();
        (pickup ? m().pickupEchest : m().dropoffEchest).set(pos);
        info("%s ender chest set to %d, %d, %d.", pickup ? "Pickup" : "Dropoff", pos.getX(), pos.getY(), pos.getZ());
        return SINGLE_SUCCESS;
    }

    private int filterHand(boolean add) {
        ItemStack held = mc.player.getMainHandItem();
        if (held.isEmpty()) {
            error("Hold the item in your main hand first.");
            return SINGLE_SUCCESS;
        }
        Item item = held.getItem();
        List<Item> list = new ArrayList<>(m().filterItems.get());
        String name = BuiltInRegistries.ITEM.getKey(item).toString();
        if (add) {
            if (!list.contains(item)) list.add(item);
            info("Added %s to the filter list. Filter mode is %s.", name, m().filterMode.get());
        } else {
            list.remove(item);
            info("Removed %s from the filter list.", name);
        }
        m().filterItems.set(list);
        if (add && m().filterMode.get() == StashMover.FilterMode.Everything) {
            info("Tip: the list is only used in whitelist or blacklist mode. Type '.stashmover filter whitelist' or '.stashmover filter blacklist'.");
        }
        return SINGLE_SUCCESS;
    }

    private int filterList() {
        List<Item> list = m().filterItems.get();
        info("Filter mode: %s. %d item(s) in the list:", m().filterMode.get(), list.size());
        for (Item item : list) info(" - " + BuiltInRegistries.ITEM.getKey(item));
        return SINGLE_SUCCESS;
    }

    private int filterMode(StashMover.FilterMode mode) {
        m().filterMode.set(mode);
        info("Filter mode set to %s.", mode);
        return SINGLE_SUCCESS;
    }

    private int scan(boolean pickup) {
        StashMover m = m();
        Area area = pickup ? m.pickupArea() : m.dropoffArea();
        if (!area.isSet()) {
            error("Set the %s area first.", pickup ? "pickup" : "dropoff");
            return SINGLE_SUCCESS;
        }
        List<StashContainer> list = pickup ? m.scanPickup() : m.scanDropoff();
        long doubles = list.stream().filter(c -> c.parts().size() > 1).count();
        long hoppers = list.stream().filter(StashContainer::hopper).count();
        long fed = list.stream().filter(StashContainer::fed).count();
        long drained = list.stream().filter(StashContainer::drained).count();
        var data = m.shared().view();
        long empty = list.stream().filter(c -> data.emptyUntil.containsKey(c.key())).count();
        long sorted = list.stream().filter(c -> data.dropAssign.containsKey(c.key())).count();

        info("%s area: %d containers found (%d double chests, %d hoppers).", pickup ? "Pickup" : "Dropoff", list.size(), doubles, hoppers);
        info("%d are filled by a hopper, %d have a hopper under them that drains them.", fed, drained);
        if (pickup) info("%d already marked empty.", empty);
        else info("%d already have an item type assigned for sorting.", sorted);
        info("Only containers in chunks you have loaded are found. They are outlined in the world while 'render' is on.");
        return SINGLE_SUCCESS;
    }

    private int help() {
        info("--- 6b6t Stash Mover ---");
        info(".stashmover pickup pos1 / pos2  - set pickup corners where you stand (or add x y z)");
        info(".stashmover dropoff pos1 / pos2 - set dropoff corners");
        info(".stashmover echest pickup / dropoff / auto - look at an ender chest to pick it");
        info(".stashmover filter everything / whitelist / blacklist / shulkers - what to take");
        info(".stashmover filter add / remove - add or remove the item in your hand");
        info(".stashmover filter list / clear");
        info(".stashmover scan [pickup|dropoff] - count containers and hoppers");
        info(".stashmover start / stop / status");
        info(".stashmover reset - forget which chests are empty / sorted (shared by all bots)");
        return SINGLE_SUCCESS;
    }
}
