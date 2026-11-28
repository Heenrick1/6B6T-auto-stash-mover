package com.heenrick.stashmover.commands;

import com.heenrick.stashmover.modules.StashMover;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import meteordevelopment.meteorclient.commands.Command;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;

/**
 * Chat command: type {@code .stashmover help} in game. Everything here can also be done in the
 * "Stash Mover" tab of the Meteor menu.
 */
public class StashMoverCommand extends Command {
    public StashMoverCommand() {
        super("stashmover", "Set up and control the 6b6t stash mover.", "sm");
    }

    private static StashMover m() {
        return Modules.get().get(StashMover.class);
    }

    private static int run(Runnable r) {
        r.run();
        return SINGLE_SUCCESS;
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.executes(_ -> help());
        builder.then(literal("help").executes(_ -> help()));

        builder.then(literal("pickup")
            .then(corner("pos1", true, true))
            .then(corner("pos2", true, false)));
        builder.then(literal("dropoff")
            .then(corner("pos1", false, true))
            .then(corner("pos2", false, false)));

        builder.then(literal("echest")
            .then(literal("pickup").executes(_ -> run(() -> m().setEchestFromCrosshair(true))))
            .then(literal("dropoff").executes(_ -> run(() -> m().setEchestFromCrosshair(false))))
            .then(literal("auto").executes(_ -> run(() -> m().autoEchests()))));

        builder.then(literal("filter")
            .then(literal("add").executes(_ -> run(() -> m().filterHand(true))))
            .then(literal("remove").executes(_ -> run(() -> m().filterHand(false))))
            .then(literal("clear").executes(_ -> run(() -> {
                m().filterItems.set(new ArrayList<>());
                info("Filter list cleared.");
            })))
            .then(literal("list").executes(_ -> run(() -> m().printFilter())))
            .then(literal("everything").executes(_ -> filterMode(StashMover.FilterMode.Everything)))
            .then(literal("whitelist").executes(_ -> filterMode(StashMover.FilterMode.Whitelist)))
            .then(literal("blacklist").executes(_ -> filterMode(StashMover.FilterMode.Blacklist)))
            .then(literal("shulkers").executes(_ -> filterMode(StashMover.FilterMode.ShulkersOnly))));

        builder.then(literal("scan")
            .executes(_ -> run(() -> m().printScan(true)))
            .then(literal("pickup").executes(_ -> run(() -> m().printScan(true))))
            .then(literal("dropoff").executes(_ -> run(() -> m().printScan(false)))));
        builder.then(literal("status").executes(_ -> run(() -> m().printStatus())));
        builder.then(literal("start").executes(_ -> run(() -> {
            if (!m().isActive()) m().toggle();
        })));
        builder.then(literal("stop").executes(_ -> run(() -> {
            if (m().isActive()) m().toggle();
        })));
        builder.then(literal("reset").executes(_ -> run(() -> m().resetShared())));
    }

    private LiteralArgumentBuilder<ClientSuggestionProvider> corner(String name, boolean pickup, boolean first) {
        return literal(name)
            .executes(_ -> run(() -> m().setCornerHere(pickup, first)))
            .then(argument("x", IntegerArgumentType.integer())
                .then(argument("y", IntegerArgumentType.integer())
                    .then(argument("z", IntegerArgumentType.integer())
                        .executes(ctx -> run(() -> m().setCorner(pickup, first, readPos(ctx)))))));
    }

    private static BlockPos readPos(CommandContext<ClientSuggestionProvider> ctx) {
        return new BlockPos(
            IntegerArgumentType.getInteger(ctx, "x"),
            IntegerArgumentType.getInteger(ctx, "y"),
            IntegerArgumentType.getInteger(ctx, "z"));
    }

    private int filterMode(StashMover.FilterMode mode) {
        m().filterMode.set(mode);
        info("Filter mode set to %s.", mode);
        return SINGLE_SUCCESS;
    }

    private int help() {
        info("--- 6b6t Stash Mover --- (everything here is also in the 'Stash Mover' tab of the Meteor menu)");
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
