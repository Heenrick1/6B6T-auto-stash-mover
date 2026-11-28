package com.heenrick.stashmover;

import com.heenrick.stashmover.commands.StashMoverCommand;
import com.heenrick.stashmover.gui.StashMoverTab;
import com.heenrick.stashmover.modules.StashMover;
import com.heenrick.stashmover.modules.TpaAutoAccept;
import com.mojang.logging.LogUtils;
import meteordevelopment.meteorclient.addons.GithubRepo;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.commands.Commands;
import meteordevelopment.meteorclient.gui.tabs.Tabs;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;
import org.slf4j.Logger;

public class StashMoverAddon extends MeteorAddon {
    public static final Logger LOG = LogUtils.getLogger();
    public static final Category CATEGORY = new Category("Stash Mover");

    @Override
    public void onInitialize() {
        LOG.info("Initializing 6b6t Stash Mover");

        Modules.get().add(new StashMover());
        Modules.get().add(new TpaAutoAccept());

        Commands.add(new StashMoverCommand());

        // Own tab in the Meteor menu (next to Modules, Config, Baritone ...)
        Tabs.add(new StashMoverTab());
    }

    @Override
    public void onRegisterCategories() {
        Modules.registerCategory(CATEGORY);
    }

    @Override
    public String getPackage() {
        return "com.heenrick.stashmover";
    }

    @Override
    public GithubRepo getRepo() {
        return new GithubRepo("Heenrick1", "6B6T-auto-stash-mover");
    }
}
