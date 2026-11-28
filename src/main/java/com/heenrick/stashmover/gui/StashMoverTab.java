package com.heenrick.stashmover.gui;

import com.heenrick.stashmover.modules.StashMover;
import com.heenrick.stashmover.modules.TpaAutoAccept;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.tabs.Tab;
import meteordevelopment.meteorclient.gui.tabs.TabScreen;
import meteordevelopment.meteorclient.gui.tabs.WindowTabScreen;
import meteordevelopment.meteorclient.gui.widgets.WLabel;
import meteordevelopment.meteorclient.gui.widgets.containers.WContainer;
import meteordevelopment.meteorclient.gui.widgets.containers.WHorizontalList;
import meteordevelopment.meteorclient.gui.widgets.containers.WSection;
import meteordevelopment.meteorclient.gui.widgets.pressable.WButton;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.gui.screens.Screen;

/**
 * A "Stash Mover" tab in the Meteor menu, next to Modules / Config / Baritone.
 * Everything needed to set the bot up is here: buttons for the areas and ender chests,
 * plus all the settings of both modules.
 */
public class StashMoverTab extends Tab {
    public StashMoverTab() {
        super("Stash Mover");
    }

    @Override
    public TabScreen createScreen(GuiTheme theme) {
        return new StashMoverScreen(theme, this);
    }

    @Override
    public boolean isScreen(Screen screen) {
        return screen instanceof StashMoverScreen;
    }

    private static class StashMoverScreen extends WindowTabScreen {
        private final StashMover mover;
        private final TpaAutoAccept acceptor;
        private WContainer moverSettings;
        private WContainer acceptSettings;
        private WLabel statusLabel;
        private WLabel areasLabel;
        private WButton toggleButton;
        private WButton acceptToggle;

        StashMoverScreen(GuiTheme theme, Tab tab) {
            super(theme, tab);
            mover = Modules.get().get(StashMover.class);
            acceptor = Modules.get().get(TpaAutoAccept.class);
            mover.settings.onActivated();
            acceptor.settings.onActivated();
        }

        @Override
        public void initWidgets() {
            // ---- Status + start / stop
            WSection control = add(theme.section("Control")).expandX().widget();
            statusLabel = control.add(theme.label("Status: OFF")).expandX().widget();
            areasLabel = control.add(theme.label("Pickup: not set")).expandX().widget();

            WHorizontalList row = control.add(theme.horizontalList()).expandX().widget();
            toggleButton = row.add(theme.button("Start bot")).expandX().widget();
            toggleButton.action = mover::toggle;
            row.add(theme.button("Scan pickup")).expandX().widget().action = () -> mover.printScan(true);
            row.add(theme.button("Scan dropoff")).expandX().widget().action = () -> mover.printScan(false);
            WButton reset = row.add(theme.confirmedButton("Reset memory", "Sure?")).expandX().widget();
            reset.action = mover::resetShared;
            reset.tooltip = "Forget which chests are empty, claimed or sorted (for all bots).";

            // ---- Quick setup buttons
            WSection setup = add(theme.section("Quick Setup (click while standing / looking in game)")).expandX().widget();
            setup.add(theme.label("Stand on a corner of the area, then click the button. The box shows up in the world.")).expandX();

            WHorizontalList pickup = setup.add(theme.horizontalList()).expandX().widget();
            pickup.add(theme.button("Pickup corner 1 = here")).expandX().widget().action = () -> mover.setCornerHere(true, true);
            pickup.add(theme.button("Pickup corner 2 = here")).expandX().widget().action = () -> mover.setCornerHere(true, false);

            WHorizontalList dropoff = setup.add(theme.horizontalList()).expandX().widget();
            dropoff.add(theme.button("Dropoff corner 1 = here")).expandX().widget().action = () -> mover.setCornerHere(false, true);
            dropoff.add(theme.button("Dropoff corner 2 = here")).expandX().widget().action = () -> mover.setCornerHere(false, false);

            setup.add(theme.label("Ender chests are found automatically. To choose one, look at it, then click:")).expandX();
            WHorizontalList echest = setup.add(theme.horizontalList()).expandX().widget();
            echest.add(theme.button("Pickup ender chest = looking at")).expandX().widget().action = () -> mover.setEchestFromCrosshair(true);
            echest.add(theme.button("Dropoff ender chest = looking at")).expandX().widget().action = () -> mover.setEchestFromCrosshair(false);
            echest.add(theme.button("Auto")).widget().action = mover::autoEchests;

            setup.add(theme.label("Filter list: hold an item in your hand, then click:")).expandX();
            WHorizontalList filter = setup.add(theme.horizontalList()).expandX().widget();
            filter.add(theme.button("Add item in hand")).expandX().widget().action = () -> mover.filterHand(true);
            filter.add(theme.button("Remove item in hand")).expandX().widget().action = () -> mover.filterHand(false);
            filter.add(theme.button("Show list in chat")).expandX().widget().action = mover::printFilter;

            // ---- All stash mover settings
            WSection settingsSection = add(theme.section("Stash Mover Settings")).expandX().widget();
            moverSettings = settingsSection.add(theme.verticalList()).expandX().widget();
            moverSettings.add(theme.settings(mover.settings)).expandX();

            // ---- Tpa auto accept (dropoff account)
            WSection accept = add(theme.section("Tpa Auto Accept (only on the account at the DROPOFF)", false)).expandX().widget();
            acceptToggle = accept.add(theme.button("Turn Tpa Auto Accept ON")).expandX().widget();
            acceptToggle.action = acceptor::toggle;
            acceptSettings = accept.add(theme.verticalList()).expandX().widget();
            acceptSettings.add(theme.settings(acceptor.settings)).expandX();

            refreshLabels();
        }

        private void refreshLabels() {
            if (statusLabel == null) return;
            statusLabel.set("Status: " + (mover.isActive() ? "ON - " : "OFF - ") + mover.status());
            areasLabel.set("Pickup: " + (mover.pickupArea().isSet() ? mover.pickupArea() : "not set")
                + "    Dropoff: " + (mover.dropoffArea().isSet() ? mover.dropoffArea() : "not set"));
            toggleButton.set(mover.isActive() ? "Stop bot" : "Start bot");
            acceptToggle.set(acceptor.isActive() ? "Turn Tpa Auto Accept OFF" : "Turn Tpa Auto Accept ON");
        }

        @Override
        public void tick() {
            super.tick();
            mover.settings.tick(moverSettings, theme);
            acceptor.settings.tick(acceptSettings, theme);
            refreshLabels();
        }

        @Override
        protected void onClosed() {
            Modules.get().save();
        }
    }
}
