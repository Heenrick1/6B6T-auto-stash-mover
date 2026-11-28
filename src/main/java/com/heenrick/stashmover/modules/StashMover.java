package com.heenrick.stashmover.modules;

import com.heenrick.stashmover.StashMoverAddon;
import com.heenrick.stashmover.util.Area;
import com.heenrick.stashmover.util.ContainerScanner;
import com.heenrick.stashmover.util.SharedState;
import com.heenrick.stashmover.util.StashContainer;
import com.heenrick.stashmover.util.Walker;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.game.OpenScreenEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BlockPosSetting;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.ItemListSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.settings.StringSetting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.EventPriority;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The stash mover bot.
 * <p>
 * One "trip" looks like this:
 * <ol>
 *     <li>At the pickup: take items out of chests (and put them in the ender chest if that mode is on).</li>
 *     <li>Send /tpa to the friend standing at the dropoff and wait to be teleported.</li>
 *     <li>At the dropoff: put the items into chests, one item type per chest (sorting).</li>
 *     <li>Send /kill. You respawn at your bed, which is at the pickup. Repeat.</li>
 * </ol>
 */
public class StashMover extends Module {
    public enum EchestMode { InventoryOnly, Single, Double }

    public enum FilterMode { Everything, Whitelist, Blacklist, ShulkersOnly }

    public enum Coordination { None, SharedFile, SplitByIndex }

    public enum SortMode { ByItem, None }

    private enum State {
        PLAN_PICKUP, GOTO_CONTAINER, LOOT,
        GOTO_ECHEST_PICKUP, FILL_ECHEST,
        REQUEST_TPA, WAIT_TPA,
        PLAN_DROPOFF, GOTO_DROP, DEPOSIT,
        GOTO_ECHEST_DROP, EMPTY_ECHEST,
        KILL, WAIT_RESPAWN,
        OPENING
    }

    // ------------------------------------------------------------------ settings

    private final SettingGroup sgAreas = settings.createGroup("Areas");
    private final SettingGroup sgFilter = settings.createGroup("What To Take");
    private final SettingGroup sgEchest = settings.createGroup("Ender Chest");
    private final SettingGroup sgTravel = settings.createGroup("Travel (/tpa and /kill)");
    private final SettingGroup sgMulti = settings.createGroup("Multiple Bots");
    private final SettingGroup sgHoppers = settings.createGroup("Hoppers");
    private final SettingGroup sgSort = settings.createGroup("Dropoff Sorting");
    private final SettingGroup sgTiming = settings.createGroup("Timing");
    private final SettingGroup sgRender = settings.createGroup("Render");

    // Areas
    public final Setting<BlockPos> pickupPos1 = sgAreas.add(new BlockPosSetting.Builder()
        .name("pickup-corner-1").description("First corner of the area to take items FROM. Tip: use '.stashmover pickup pos1'.")
        .defaultValue(BlockPos.ZERO).build());
    public final Setting<BlockPos> pickupPos2 = sgAreas.add(new BlockPosSetting.Builder()
        .name("pickup-corner-2").description("Second corner of the pickup area. Tip: use '.stashmover pickup pos2'.")
        .defaultValue(BlockPos.ZERO).build());
    public final Setting<BlockPos> dropoffPos1 = sgAreas.add(new BlockPosSetting.Builder()
        .name("dropoff-corner-1").description("First corner of the area to put items INTO. Tip: use '.stashmover dropoff pos1'.")
        .defaultValue(BlockPos.ZERO).build());
    public final Setting<BlockPos> dropoffPos2 = sgAreas.add(new BlockPosSetting.Builder()
        .name("dropoff-corner-2").description("Second corner of the dropoff area. Tip: use '.stashmover dropoff pos2'.")
        .defaultValue(BlockPos.ZERO).build());
    public final Setting<Integer> extraHeight = sgAreas.add(new IntSetting.Builder()
        .name("extra-height").description("Grows both areas this many blocks up AND down, so chests stacked above the corners are included.")
        .defaultValue(3).range(0, 32).sliderRange(0, 10).build());
    private final Setting<Boolean> takeChests = sgAreas.add(new BoolSetting.Builder()
        .name("pickup-chests").description("Take from chests and trapped chests (single and double).").defaultValue(true).build());
    private final Setting<Boolean> takeBarrels = sgAreas.add(new BoolSetting.Builder()
        .name("pickup-barrels").description("Take from barrels.").defaultValue(true).build());
    private final Setting<Boolean> takeShulkers = sgAreas.add(new BoolSetting.Builder()
        .name("pickup-placed-shulkers").description("Take from shulker boxes that are placed down as blocks.").defaultValue(true).build());
    private final Setting<Boolean> takeDispensers = sgAreas.add(new BoolSetting.Builder()
        .name("pickup-dispensers").description("Take from dispensers and droppers.").defaultValue(false).build());
    private final Setting<Boolean> dropBarrels = sgAreas.add(new BoolSetting.Builder()
        .name("dropoff-barrels").description("Also put items into barrels at the dropoff (chests are always used).").defaultValue(true).build());

    // Filter
    public final Setting<FilterMode> filterMode = sgFilter.add(new EnumSetting.Builder<FilterMode>()
        .name("filter-mode")
        .description("Everything = take all. Whitelist = ONLY take listed items. Blacklist = take all EXCEPT listed items. ShulkersOnly = only shulker boxes.")
        .defaultValue(FilterMode.Everything).build());
    public final Setting<List<Item>> filterItems = sgFilter.add(new ItemListSetting.Builder()
        .name("filter-items").description("The items used by the whitelist / blacklist. Tip: hold an item and type '.stashmover filter add'.")
        .visible(() -> filterMode.get() == FilterMode.Whitelist || filterMode.get() == FilterMode.Blacklist)
        .build());

    // Ender chest
    public final Setting<EchestMode> echestMode = sgEchest.add(new EnumSetting.Builder<EchestMode>()
        .name("ender-chest-mode")
        .description("InventoryOnly = carry in inventory (36 stacks, lost if you die). Single = carry ONLY in the ender chest (27 stacks, never lost). Double = ender chest + inventory (63 stacks).")
        .defaultValue(EchestMode.Double).build());
    public final Setting<BlockPos> pickupEchest = sgEchest.add(new BlockPosSetting.Builder()
        .name("pickup-ender-chest").description("Ender chest at the pickup. Leave 0,0,0 to use the closest one automatically.")
        .defaultValue(BlockPos.ZERO).visible(() -> echestMode.get() != EchestMode.InventoryOnly).build());
    public final Setting<BlockPos> dropoffEchest = sgEchest.add(new BlockPosSetting.Builder()
        .name("dropoff-ender-chest").description("Ender chest at the dropoff. Leave 0,0,0 to use the closest one automatically.")
        .defaultValue(BlockPos.ZERO).visible(() -> echestMode.get() != EchestMode.InventoryOnly).build());
    private final Setting<Integer> echestSearchRange = sgEchest.add(new IntSetting.Builder()
        .name("ender-chest-search-range").description("How far outside an area to look for an ender chest automatically.")
        .defaultValue(16).range(0, 64).sliderRange(0, 32).visible(() -> echestMode.get() != EchestMode.InventoryOnly).build());

    // Travel
    public final Setting<String> tpaTarget = sgTravel.add(new StringSetting.Builder()
        .name("tpa-target").description("Name of your friend / alt that stands at the dropoff and accepts your /tpa.")
        .defaultValue("").build());
    private final Setting<String> tpaCommand = sgTravel.add(new StringSetting.Builder()
        .name("tpa-command").description("Command used to go to the dropoff. {target} is replaced by the tpa-target name.")
        .defaultValue("/tpa {target}").build());
    private final Setting<String> killCommand = sgTravel.add(new StringSetting.Builder()
        .name("kill-command").description("Command used to go back to the pickup (you respawn at your bed).")
        .defaultValue("/kill").build());
    private final Setting<Integer> tpaTimeout = sgTravel.add(new IntSetting.Builder()
        .name("tpa-timeout").description("Seconds to wait for the teleport before asking again.")
        .defaultValue(30).range(5, 300).sliderRange(5, 120).build());
    private final Setting<Integer> tpaRetries = sgTravel.add(new IntSetting.Builder()
        .name("tpa-retries").description("How many times to send /tpa before giving up and turning the bot off.")
        .defaultValue(5).range(1, 50).sliderRange(1, 20).build());
    private final Setting<Integer> respawnTimeout = sgTravel.add(new IntSetting.Builder()
        .name("respawn-timeout").description("Seconds to wait after /kill to show up at the pickup before trying again.")
        .defaultValue(20).range(5, 300).sliderRange(5, 120).build());
    private final Setting<Integer> killRetries = sgTravel.add(new IntSetting.Builder()
        .name("kill-retries").description("How many times to try /kill before giving up (for example if your bed is missing).")
        .defaultValue(3).range(1, 20).sliderRange(1, 10).build());
    private final Setting<Integer> arrivalMargin = sgTravel.add(new IntSetting.Builder()
        .name("arrival-margin").description("You count as 'arrived' at an area if you are within this many blocks of it.")
        .defaultValue(12).range(0, 64).sliderRange(0, 32).build());
    private final Setting<Integer> arrivalWait = sgTravel.add(new IntSetting.Builder()
        .name("arrival-wait").description("Ticks (20 = 1 second) to wait after arriving so chunks and chests can load.")
        .defaultValue(60).range(0, 400).sliderRange(0, 200).build());

    // Multiple bots
    public final Setting<Coordination> coordination = sgMulti.add(new EnumSetting.Builder<Coordination>()
        .name("coordination")
        .description("None = one bot. SharedFile = bots on the SAME PC share a file so they never open the same chest. SplitByIndex = each bot only takes from its own share of the chests (works across PCs).")
        .defaultValue(Coordination.SharedFile).build());
    public final Setting<String> sharedFolder = sgMulti.add(new StringSetting.Builder()
        .name("shared-folder").description("Folder that ALL bots use for the shared file. Leave empty for '<your user folder>/6b6t-stash-mover'.")
        .defaultValue("").visible(() -> coordination.get() == Coordination.SharedFile).build());
    public final Setting<Integer> botIndex = sgMulti.add(new IntSetting.Builder()
        .name("bot-number").description("This bot's number, starting at 0 (0, 1, 2 ...).")
        .defaultValue(0).range(0, 63).sliderRange(0, 10).visible(() -> coordination.get() == Coordination.SplitByIndex).build());
    public final Setting<Integer> botCount = sgMulti.add(new IntSetting.Builder()
        .name("bot-count").description("How many bots are running in total.")
        .defaultValue(1).range(1, 64).sliderRange(1, 10).visible(() -> coordination.get() == Coordination.SplitByIndex).build());
    private final Setting<Integer> claimSeconds = sgMulti.add(new IntSetting.Builder()
        .name("claim-time").description("Seconds a chest stays reserved for the bot that is using it. Must be longer than looting one chest takes.")
        .defaultValue(90).range(10, 600).sliderRange(10, 300).visible(() -> coordination.get() == Coordination.SharedFile).build());

    // Hoppers
    private final Setting<Boolean> takeHoppers = sgHoppers.add(new BoolSetting.Builder()
        .name("pickup-hoppers").description("Also take items that are sitting inside hoppers in the pickup area.").defaultValue(true).build());
    private final Setting<Boolean> recheckFed = sgHoppers.add(new BoolSetting.Builder()
        .name("recheck-hopper-fed").description("Containers that a hopper is filling get checked again later instead of being marked empty forever.").defaultValue(true).build());
    private final Setting<Integer> recheckSeconds = sgHoppers.add(new IntSetting.Builder()
        .name("recheck-after").description("Seconds before a hopper-fed container is checked again.")
        .defaultValue(30).range(5, 600).sliderRange(5, 120).visible(recheckFed::get).build());
    private final Setting<Integer> finalWait = sgHoppers.add(new IntSetting.Builder()
        .name("final-hopper-wait").description("When everything looks empty but hoppers are still moving items, wait this many seconds for them before stopping.")
        .defaultValue(60).range(0, 1800).sliderRange(0, 300).build());
    private final Setting<Boolean> avoidDrained = sgHoppers.add(new BoolSetting.Builder()
        .name("avoid-drained-dropoff").description("Don't put items into dropoff containers that have a working hopper under them (the hopper would move the items away and mess up sorting).").defaultValue(true).build());

    // Sorting
    private final Setting<SortMode> sortMode = sgSort.add(new EnumSetting.Builder<SortMode>()
        .name("sort-mode").description("ByItem = every dropoff container holds one item type. None = just fill containers in order.")
        .defaultValue(SortMode.ByItem).build());
    private final Setting<Boolean> groupShulkers = sgSort.add(new BoolSetting.Builder()
        .name("group-shulker-colors").description("Treat all shulker box colours as the same item when sorting.")
        .defaultValue(false).visible(() -> sortMode.get() == SortMode.ByItem).build());
    private final Setting<Boolean> allowMixing = sgSort.add(new BoolSetting.Builder()
        .name("mix-when-out-of-space").description("If no empty container is left for a new item type, put it anywhere with space instead of stopping.")
        .defaultValue(true).visible(() -> sortMode.get() == SortMode.ByItem).build());

    // Timing
    private final Setting<Integer> clickDelay = sgTiming.add(new IntSetting.Builder()
        .name("click-delay").description("Ticks between moving two stacks. Higher = slower but safer from anti-cheat kicks.")
        .defaultValue(2).range(0, 20).sliderRange(0, 10).build());
    private final Setting<Integer> actionDelay = sgTiming.add(new IntSetting.Builder()
        .name("action-delay").description("Ticks to wait between opening/closing containers.")
        .defaultValue(6).range(0, 60).sliderRange(0, 20).build());
    private final Setting<Integer> openTimeout = sgTiming.add(new IntSetting.Builder()
        .name("open-timeout").description("Ticks to wait for a container to open before trying again.")
        .defaultValue(40).range(5, 200).sliderRange(5, 100).build());
    private final Setting<Integer> reach = sgTiming.add(new IntSetting.Builder()
        .name("reach").description("How close (in blocks) to get to a container before opening it.")
        .defaultValue(4).range(2, 5).build());
    private final Setting<Boolean> useBaritone = sgTiming.add(new BoolSetting.Builder()
        .name("use-baritone").description("Walk with Baritone if it is installed. Without Baritone the bot walks in straight lines.")
        .defaultValue(true).build());

    // Render
    private final Setting<Boolean> render = sgRender.add(new BoolSetting.Builder()
        .name("render").description("Draw the areas and containers in the world.").defaultValue(true).build());

    // ------------------------------------------------------------------ runtime state

    private final Walker walker = new Walker();
    private SharedState shared = new SharedState(null);
    private State state = State.PLAN_PICKUP;
    private int wait;

    private StashContainer target;          // container we're walking to / using
    private BlockPos echestPos;
    private State afterOpen;                // what to do once the container is open
    private State onOpenFail;
    private BlockPos openPos;
    private int openTicks, openAttempts, openedTicks;

    /** Free slots in the ender chest, -1 = unknown. */
    private int echestFree = -1;
    /** Used slots in the ender chest, -1 = unknown. */
    private int echestUsed = -1;

    private String depositKey;              // item type we're depositing right now
    private boolean depositAnywhere;        // "mix" fallback for this container
    private int travelAttempts;
    private long travelStart;
    private long finalWaitStart;

    private final Map<String, Long> localSkip = new HashMap<>();   // containers we failed to open
    private List<StashContainer> lastPickupScan = List.of();
    private List<StashContainer> lastDropoffScan = List.of();

    private int trips;
    private int stacksMoved;
    private String status = "Idle";

    public StashMover() {
        super(StashMoverAddon.CATEGORY, "stash-mover", "Moves a stash from the pickup area to the dropoff area using /tpa and /kill.");
    }

    // ------------------------------------------------------------------ public helpers (used by the command)

    public Area pickupArea() {
        return new Area(pickupPos1.get(), pickupPos2.get(), extraHeight.get());
    }

    public Area dropoffArea() {
        return new Area(dropoffPos1.get(), dropoffPos2.get(), extraHeight.get());
    }

    public SharedState shared() {
        if (shared == null) shared = createShared();
        return shared;
    }

    public String status() {
        return status + " | trips: " + trips + " | stacks moved: " + stacksMoved
            + " | ender chest: " + (echestUsed < 0 ? "?" : echestUsed + "/27");
    }

    public List<StashContainer> scanPickup() {
        lastPickupScan = ContainerScanner.scan(pickupArea(), this::isPickupContainer);
        return lastPickupScan;
    }

    public List<StashContainer> scanDropoff() {
        lastDropoffScan = ContainerScanner.scan(dropoffArea(), this::isDropoffContainer);
        return lastDropoffScan;
    }

    public boolean shouldTake(ItemStack stack) {
        if (stack.isEmpty()) return false;
        Item item = stack.getItem();
        return switch (filterMode.get()) {
            case Everything -> true;
            case Whitelist -> filterItems.get().contains(item);
            case Blacklist -> !filterItems.get().contains(item);
            case ShulkersOnly -> isShulker(item);
        };
    }

    public Path sharedFolderPath() {
        String custom = sharedFolder.get().trim();
        if (!custom.isEmpty()) return Path.of(custom);
        return Path.of(System.getProperty("user.home"), "6b6t-stash-mover");
    }

    // ------------------------------------------------------------------ setup actions (used by the tab and the command)

    public void setCorner(boolean pickup, boolean first, BlockPos pos) {
        Setting<BlockPos> s = pickup ? (first ? pickupPos1 : pickupPos2) : (first ? dropoffPos1 : dropoffPos2);
        s.set(pos.immutable());
        Area area = pickup ? pickupArea() : dropoffArea();
        info("%s corner %d set to %d, %d, %d.", pickup ? "Pickup" : "Dropoff", first ? 1 : 2, pos.getX(), pos.getY(), pos.getZ());
        if (area.isSet()) info("%s area is now %s (%d blocks).", pickup ? "Pickup" : "Dropoff", area, area.volume());
    }

    public void setCornerHere(boolean pickup, boolean first) {
        if (mc.player == null) return;
        setCorner(pickup, first, mc.player.blockPosition());
    }

    public void setEchestFromCrosshair(boolean pickup) {
        if (mc.player == null || mc.level == null) return;
        HitResult hit = mc.hitResult;
        if (!(hit instanceof BlockHitResult bhr) || hit.getType() != HitResult.Type.BLOCK
            || !(mc.level.getBlockState(bhr.getBlockPos()).getBlock() instanceof EnderChestBlock)) {
            error("Look at an ender chest first (crosshair on it), then try again.");
            return;
        }
        BlockPos pos = bhr.getBlockPos().immutable();
        (pickup ? pickupEchest : dropoffEchest).set(pos);
        info("%s ender chest set to %d, %d, %d.", pickup ? "Pickup" : "Dropoff", pos.getX(), pos.getY(), pos.getZ());
    }

    public void autoEchests() {
        pickupEchest.set(BlockPos.ZERO);
        dropoffEchest.set(BlockPos.ZERO);
        info("Ender chests will be found automatically.");
    }

    public void filterHand(boolean add) {
        if (mc.player == null) return;
        ItemStack held = mc.player.getMainHandItem();
        if (held.isEmpty()) {
            error("Hold the item in your main hand first.");
            return;
        }
        Item item = held.getItem();
        List<Item> list = new ArrayList<>(filterItems.get());
        String name = BuiltInRegistries.ITEM.getKey(item).toString();
        if (add) {
            if (!list.contains(item)) list.add(item);
            info("Added %s to the filter list. Filter mode is %s.", name, filterMode.get());
        } else {
            list.remove(item);
            info("Removed %s from the filter list.", name);
        }
        filterItems.set(list);
        if (add && (filterMode.get() == FilterMode.Everything || filterMode.get() == FilterMode.ShulkersOnly)) {
            info("Tip: the list is only used when filter-mode is Whitelist or Blacklist.");
        }
    }

    public void printFilter() {
        List<Item> list = filterItems.get();
        info("Filter mode: %s. %d item(s) in the list:", filterMode.get(), list.size());
        for (Item item : list) info(" - " + BuiltInRegistries.ITEM.getKey(item));
    }

    public void printScan(boolean pickup) {
        Area area = pickup ? pickupArea() : dropoffArea();
        if (!area.isSet()) {
            error("Set the %s area first.", pickup ? "pickup" : "dropoff");
            return;
        }
        if (mc.level == null) return;
        List<StashContainer> list = pickup ? scanPickup() : scanDropoff();
        long doubles = list.stream().filter(c -> c.parts().size() > 1).count();
        long hoppers = list.stream().filter(StashContainer::hopper).count();
        long fed = list.stream().filter(StashContainer::fed).count();
        long drained = list.stream().filter(StashContainer::drained).count();
        SharedState.Data data = shared().view();
        long empty = list.stream().filter(c -> data.emptyUntil.containsKey(c.key())).count();
        long sorted = list.stream().filter(c -> data.dropAssign.containsKey(c.key())).count();

        info("%s area: %d containers found (%d double chests, %d hoppers).", pickup ? "Pickup" : "Dropoff", list.size(), doubles, hoppers);
        info("%d are filled by a hopper, %d have a hopper under them that drains them.", fed, drained);
        if (pickup) info("%d already marked empty.", empty);
        else info("%d already have an item type assigned for sorting.", sorted);
        info("Only containers in chunks you have loaded are found. They are outlined in the world while 'render' is on.");
    }

    public void printStatus() {
        info("Bot is " + (isActive() ? "ON" : "OFF") + ". " + status());
        info("Pickup: " + (pickupArea().isSet() ? pickupArea() : "not set"));
        info("Dropoff: " + (dropoffArea().isSet() ? dropoffArea() : "not set"));
    }

    public void resetShared() {
        shared().reset();
        info("Forgot all claimed / empty / sorted containers. Everything will be checked again.");
    }

    // ------------------------------------------------------------------ lifecycle

    @Override
    public void onActivate() {
        if (mc.player == null) {
            toggle();
            return;
        }
        if (!pickupArea().isSet() || !dropoffArea().isSet()) {
            error("Set the pickup and dropoff areas first. Type '.stashmover help' in chat.");
            toggle();
            return;
        }
        if (tpaTarget.get().isBlank()) {
            error("Set 'tpa-target' to the name of the player at the dropoff that accepts your /tpa.");
            toggle();
            return;
        }

        shared = createShared();
        walker.stop();
        wait = 0;
        target = null;
        echestFree = -1;
        echestUsed = -1;
        travelAttempts = 0;
        finalWaitStart = 0;
        localSkip.clear();

        Vec3 pos = mc.player.position();
        if (dropoffArea().contains(pos, arrivalMargin.get())) {
            setState(State.PLAN_DROPOFF, "Starting at the dropoff");
        } else if (pickupArea().contains(pos, arrivalMargin.get())) {
            setState(State.PLAN_PICKUP, "Starting at the pickup");
        } else {
            error("Stand inside (or close to) the pickup or the dropoff area before turning the bot on.");
            toggle();
            return;
        }

        info("Started. Coordination: %s%s", coordination.get(),
            shared.usesFile() ? " (shared folder: " + shared.folder() + ")" : "");
        if (!Walker.baritoneInstalled()) info("Baritone is not installed, so the bot walks in straight lines. Keep the stash area open and flat.");
    }

    @Override
    public void onDeactivate() {
        walker.stop();
        releaseTarget();
        status = "Off";
    }

    private SharedState createShared() {
        return new SharedState(coordination.get() == Coordination.SharedFile ? sharedFolderPath() : null);
    }

    @EventHandler
    private void onGameLeft(GameLeftEvent event) {
        if (isActive()) toggle();
    }

    @EventHandler(priority = EventPriority.HIGH)
    private void onOpenScreen(OpenScreenEvent event) {
        if (!(event.screen instanceof DeathScreen) || mc.player == null) return;

        // Respawn right away. If we died when we did not mean to, start the pickup from scratch.
        mc.player.respawn();
        event.cancel();

        if (state != State.WAIT_RESPAWN) {
            warning("Died unexpectedly. Going back to the pickup routine.");
            releaseTarget();
            walker.stop();
            echestFree = -1;
            echestUsed = -1;
            travelAttempts = 0;
            travelStart = System.currentTimeMillis();
            setState(State.WAIT_RESPAWN, "Respawning");
        }
    }

    // ------------------------------------------------------------------ main loop

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null) return;
        if (wait > 0) {
            wait--;
            return;
        }

        switch (state) {
            case PLAN_PICKUP -> planPickup();
            case GOTO_CONTAINER -> walkThenOpen(State.LOOT, State.PLAN_PICKUP);
            case LOOT -> loot();
            case GOTO_ECHEST_PICKUP -> walkThenOpen(State.FILL_ECHEST, State.PLAN_PICKUP);
            case FILL_ECHEST -> fillEchest();
            case REQUEST_TPA -> requestTpa();
            case WAIT_TPA -> waitTpa();
            case PLAN_DROPOFF -> planDropoff();
            case GOTO_DROP -> walkThenOpen(State.DEPOSIT, State.PLAN_DROPOFF);
            case DEPOSIT -> deposit();
            case GOTO_ECHEST_DROP -> walkThenOpen(State.EMPTY_ECHEST, State.PLAN_DROPOFF);
            case EMPTY_ECHEST -> emptyEchest();
            case KILL -> kill();
            case WAIT_RESPAWN -> waitRespawn();
            case OPENING -> opening();
        }
    }

    // ------------------------------------------------------------------ pickup

    private void planPickup() {
        closeContainer();
        EchestMode mode = echestMode.get();
        boolean useEchest = mode != EchestMode.InventoryOnly;

        // 1. Learn what is in the ender chest first.
        if (useEchest && echestFree < 0) {
            if (!goToEchest(true)) return;
            setState(State.GOTO_ECHEST_PICKUP, "Checking the ender chest");
            return;
        }

        int invFree = inventoryFreeSlots();
        int carried = inventoryUsedSlots();

        // 2. Move loot from the inventory into the ender chest when needed.
        boolean dumpNow = useEchest && carried > 0 && echestFree > 0
            && (invFree == 0 || (mode == EchestMode.Single && carried >= echestFree));
        if (dumpNow) {
            if (!goToEchest(true)) return;
            setState(State.GOTO_ECHEST_PICKUP, "Filling the ender chest");
            return;
        }

        // 3. Are we full?
        boolean full = switch (mode) {
            case InventoryOnly -> invFree == 0;
            case Single -> echestFree == 0;
            case Double -> invFree == 0 && echestFree == 0;
        };
        if (full) {
            startTravel();
            return;
        }

        // 4. Find the next container.
        StashContainer next = nextPickupContainer();
        if (next == null) {
            if (mode == EchestMode.Single && carried > 0 && echestFree > 0) {
                if (!goToEchest(true)) return;
                setState(State.GOTO_ECHEST_PICKUP, "Filling the ender chest");
                return;
            }
            if (carried > 0 || echestUsed > 0) {
                startTravel();
                return;
            }

            // Nothing left. Hoppers might still be bringing items, so wait a bit.
            boolean hoppersBusy = lastPickupScan.stream().anyMatch(StashContainer::fed);
            if (hoppersBusy && finalWait.get() > 0) {
                if (finalWaitStart == 0) finalWaitStart = System.currentTimeMillis();
                if (System.currentTimeMillis() - finalWaitStart < finalWait.get() * 1000L) {
                    status = "Waiting for hoppers to move more items";
                    wait = 20;
                    return;
                }
            }

            info("The pickup area is empty. Finished after %d trips and %d stacks.", trips, stacksMoved);
            toggle();
            return;
        }

        finalWaitStart = 0;
        if (!claim(next)) {
            wait = 2;
            return;
        }
        target = next;
        walker.start(next.parts(), reach.get(), useBaritone.get());
        setState(State.GOTO_CONTAINER, "Walking to container at " + next.key());
    }

    private StashContainer nextPickupContainer() {
        List<StashContainer> list = scanPickup();
        SharedState.Data data = shared().view();
        String me = me();
        long now = System.currentTimeMillis();
        localSkip.values().removeIf(t -> t < now);

        Vec3 eyes = mc.player.getEyePosition();
        return list.stream()
            .filter(c -> !data.emptyUntil.containsKey(c.key()))
            .filter(c -> !localSkip.containsKey(c.key()))
            .filter(c -> {
                SharedState.Claim claim = data.claims.get(c.key());
                return claim == null || claim.owner.equals(me);
            })
            .filter(this::isMine)
            .min(Comparator.comparingDouble(c -> eyes.distanceToSqr(Vec3.atCenterOf(c.pos()))))
            .orElse(null);
    }

    /** SplitByIndex: each bot only handles its own share of the containers. */
    private boolean isMine(StashContainer c) {
        if (coordination.get() != Coordination.SplitByIndex || botCount.get() <= 1) return true;
        long h = c.pos().asLong();
        h ^= (h >>> 33);
        h *= 0xff51afd7ed558ccdL;
        h ^= (h >>> 33);
        return Math.floorMod(h, botCount.get()) == botIndex.get() % botCount.get();
    }

    private void loot() {
        AbstractContainerMenu menu = mc.player.containerMenu;
        if (menu == mc.player.inventoryMenu) {
            // Closed by the server (or by you). Try again later.
            releaseTarget();
            setState(State.PLAN_PICKUP, "Container closed");
            return;
        }

        int size = containerSize(menu);
        int carried = menuUsedPlayerSlots(menu, size);
        boolean quotaReached = echestMode.get() == EchestMode.Single && echestFree >= 0 && carried >= echestFree;
        boolean noRoom = menuFreePlayerSlots(menu, size) == 0;

        int slot = -1;
        for (int i = 0; i < size; i++) {
            if (menu.getSlot(i).hasItem() && shouldTake(menu.getSlot(i).getItem())) {
                slot = i;
                break;
            }
        }

        if (slot == -1) {
            // Nothing we want is left in here.
            long until = target != null && target.fed() && recheckFed.get()
                ? System.currentTimeMillis() + recheckSeconds.get() * 1000L
                : SharedState.FOREVER;
            if (target != null) {
                String key = target.key();
                shared().update(d -> {
                    d.emptyUntil.put(key, until);
                    return null;
                });
            }
            doneWithContainer();
            return;
        }

        if (noRoom || quotaReached) {
            doneWithContainer();
            return;
        }

        InvUtils.shiftClick().slotId(slot);
        stacksMoved++;
        wait = clickDelay.get();
    }

    private void doneWithContainer() {
        closeContainer();
        releaseTarget();
        wait = actionDelay.get();
        setState(state == State.DEPOSIT ? State.PLAN_DROPOFF : State.PLAN_PICKUP, "Planning");
    }

    private void fillEchest() {
        AbstractContainerMenu menu = mc.player.containerMenu;
        if (menu == mc.player.inventoryMenu) {
            setState(State.PLAN_PICKUP, "Ender chest closed");
            return;
        }

        int size = containerSize(menu);
        echestFree = 0;
        for (int i = 0; i < size; i++) if (!menu.getSlot(i).hasItem()) echestFree++;
        echestUsed = size - echestFree;

        int from = -1;
        if (echestFree > 0) {
            for (int i = size; i < size + 36; i++) {
                if (menu.getSlot(i).hasItem()) {
                    from = i;
                    break;
                }
            }
        }

        if (from == -1) {
            closeContainer();
            wait = actionDelay.get();
            setState(State.PLAN_PICKUP, "Planning");
            return;
        }

        InvUtils.shiftClick().slotId(from);
        wait = clickDelay.get();
    }

    private boolean goToEchest(boolean pickup) {
        Area area = pickup ? pickupArea() : dropoffArea();
        BlockPos configured = pickup ? pickupEchest.get() : dropoffEchest.get();
        BlockPos pos = null;

        if (!configured.equals(BlockPos.ZERO) && mc.level.getBlockState(configured).getBlock() instanceof EnderChestBlock) {
            pos = configured;
        }
        if (pos == null) pos = ContainerScanner.findEnderChest(area, echestSearchRange.get());

        if (pos == null) {
            error("No ender chest found near the %s area. Place one there or switch ender-chest-mode to InventoryOnly.", pickup ? "pickup" : "dropoff");
            toggle();
            return false;
        }

        echestPos = pos;
        target = null;
        walker.start(List.of(pos), reach.get(), useBaritone.get());
        return true;
    }

    // ------------------------------------------------------------------ travel

    private void startTravel() {
        closeContainer();
        releaseTarget();
        travelAttempts = 0;
        setState(State.REQUEST_TPA, "Going to the dropoff");
    }

    private void requestTpa() {
        travelAttempts++;
        if (travelAttempts > tpaRetries.get()) {
            error("The /tpa was not accepted after %d tries. Is %s online and running Tpa Auto Accept?", tpaRetries.get(), tpaTarget.get());
            toggle();
            return;
        }
        ChatUtils.sendPlayerMsg(tpaCommand.get().replace("{target}", tpaTarget.get().trim()), false);
        travelStart = System.currentTimeMillis();
        setState(State.WAIT_TPA, "Waiting for /tpa to be accepted (try " + travelAttempts + ")");
    }

    private void waitTpa() {
        if (dropoffArea().contains(mc.player.position(), arrivalMargin.get())) {
            trips++;
            echestUsed = echestMode.get() == EchestMode.InventoryOnly ? 0 : -1;
            wait = arrivalWait.get();
            setState(State.PLAN_DROPOFF, "Arrived at the dropoff");
            return;
        }
        if (System.currentTimeMillis() - travelStart > tpaTimeout.get() * 1000L) {
            setState(State.REQUEST_TPA, "Asking again");
        }
    }

    private void kill() {
        closeContainer();
        if (inventoryUsedSlots() > 0) warning("Some items could not be stored and will drop when you /kill.");
        travelAttempts++;
        if (travelAttempts > killRetries.get()) {
            error("Could not get back to the pickup. Check that your bed / respawn point is at the pickup.");
            toggle();
            return;
        }
        echestFree = echestUsed >= 0 ? 27 - echestUsed : -1;
        ChatUtils.sendPlayerMsg(killCommand.get(), false);
        travelStart = System.currentTimeMillis();
        setState(State.WAIT_RESPAWN, "Going back to the pickup");
    }

    private void waitRespawn() {
        long elapsed = System.currentTimeMillis() - travelStart;
        if (mc.player.isAlive() && elapsed > 1000 && pickupArea().contains(mc.player.position(), arrivalMargin.get())) {
            travelAttempts = 0;
            wait = arrivalWait.get();
            setState(State.PLAN_PICKUP, "Back at the pickup");
            return;
        }
        if (elapsed > respawnTimeout.get() * 1000L) {
            setState(State.KILL, "Trying /kill again");
        }
    }

    // ------------------------------------------------------------------ dropoff

    private void planDropoff() {
        closeContainer();
        boolean useEchest = echestMode.get() != EchestMode.InventoryOnly;

        String key = nextInventoryKey();
        if (key == null) {
            if (useEchest && echestUsed != 0) {
                if (!goToEchest(false)) return;
                setState(State.GOTO_ECHEST_DROP, "Emptying the ender chest");
                return;
            }
            travelAttempts = 0;
            setState(State.KILL, "Dropoff done, going back");
            return;
        }

        StashContainer dest = chooseDropContainer(key);
        if (dest == null) {
            error("The dropoff area is full (or has no usable containers). Add more chests and turn the bot on again.");
            toggle();
            return;
        }
        if (!claim(dest)) {
            wait = 2;
            return;
        }

        depositKey = key;
        target = dest;
        walker.start(dest.parts(), reach.get(), useBaritone.get());
        setState(State.GOTO_DROP, "Bringing " + key + " to " + dest.key());
    }

    private StashContainer chooseDropContainer(String key) {
        List<StashContainer> list = scanDropoff();
        SharedState.Data data = shared().view();
        String me = me();
        Vec3 eyes = mc.player.getEyePosition();

        List<StashContainer> usable = new ArrayList<>();
        for (StashContainer c : list) {
            if (avoidDrained.get() && c.drained()) continue;
            if (data.dropFull.containsKey(c.key())) continue;
            if (localSkip.containsKey(c.key())) continue;
            SharedState.Claim claim = data.claims.get(c.key());
            if (claim != null && !claim.owner.equals(me)) continue;
            usable.add(c);
        }
        if (usable.isEmpty()) return null;

        Comparator<StashContainer> nearest = Comparator.comparingDouble(c -> eyes.distanceToSqr(Vec3.atCenterOf(c.pos())));
        depositAnywhere = false;

        if (sortMode.get() == SortMode.None) {
            depositAnywhere = true;
            return usable.getFirst();   // fill in order: bottom row first
        }

        // a) a container already sorted for this item
        StashContainer same = usable.stream().filter(c -> key.equals(data.dropAssign.get(c.key()))).min(nearest).orElse(null);
        if (same != null) return same;

        // b) the first container that has no item type yet (keeps the layout in order)
        StashContainer fresh = usable.stream().filter(c -> !data.dropAssign.containsKey(c.key())).findFirst().orElse(null);
        if (fresh != null) return fresh;

        // c) out of empty containers
        if (allowMixing.get()) {
            depositAnywhere = true;
            return usable.stream().min(nearest).orElse(null);
        }
        return null;
    }

    private void deposit() {
        AbstractContainerMenu menu = mc.player.containerMenu;
        if (menu == mc.player.inventoryMenu || target == null || depositKey == null) {
            releaseTarget();
            setState(State.PLAN_DROPOFF, "Container closed");
            return;
        }

        int size = containerSize(menu);
        String cKey = target.key();

        if (sortMode.get() == SortMode.ByItem && !depositAnywhere) {
            String assigned = shared().view().dropAssign.get(cKey);
            if (assigned == null) {
                // Learn what is already in here (the most common item), or claim it for our item.
                String majority = majorityKey(menu, size);
                String newAssign = majority != null ? majority : depositKey;
                shared().update(d -> {
                    d.dropAssign.putIfAbsent(cKey, newAssign);
                    return null;
                });
                assigned = shared().view().dropAssign.getOrDefault(cKey, newAssign);
            }
            if (!assigned.equals(depositKey)) {
                // This container is for something else, pick another one.
                doneWithContainer();
                return;
            }
        }

        int from = -1;
        for (int i = size; i < size + 36; i++) {
            ItemStack s = menu.getSlot(i).getItem();
            if (s.isEmpty()) continue;
            if (depositAnywhere || sortMode.get() == SortMode.None || itemKey(s.getItem()).equals(depositKey)) {
                from = i;
                break;
            }
        }

        if (from == -1) {
            doneWithContainer();
            return;
        }

        if (!hasSpaceFor(menu, size, menu.getSlot(from).getItem())) {
            shared().update(d -> {
                d.dropFull.put(cKey, SharedState.FOREVER);
                return null;
            });
            doneWithContainer();
            return;
        }

        InvUtils.shiftClick().slotId(from);
        wait = clickDelay.get();
    }

    private void emptyEchest() {
        AbstractContainerMenu menu = mc.player.containerMenu;
        if (menu == mc.player.inventoryMenu) {
            setState(State.PLAN_DROPOFF, "Ender chest closed");
            return;
        }

        int size = containerSize(menu);
        int used = 0;
        int from = -1;
        for (int i = 0; i < size; i++) {
            if (menu.getSlot(i).hasItem()) {
                used++;
                if (from == -1) from = i;
            }
        }
        echestUsed = used;

        if (from == -1 || menuFreePlayerSlots(menu, size) == 0) {
            closeContainer();
            wait = actionDelay.get();
            setState(State.PLAN_DROPOFF, "Planning");
            return;
        }

        InvUtils.shiftClick().slotId(from);
        wait = clickDelay.get();
    }

    // ------------------------------------------------------------------ walking + opening

    private void walkThenOpen(State next, State fail) {
        Walker.Result r = walker.tick();
        if (r == Walker.Result.WALKING) return;

        if (r == Walker.Result.FAILED) {
            boolean wasEchest = state == State.GOTO_ECHEST_PICKUP || state == State.GOTO_ECHEST_DROP;
            if (wasEchest) {
                // Could not reach the ender chest: nothing else will work.
                error("Could not reach the ender chest at %s.", SharedState.key(echestPos));
                toggle();
                return;
            }
            warning("Could not reach the target, skipping it for a while.");
            if (target != null) localSkip.put(target.key(), System.currentTimeMillis() + 120_000);
            releaseTarget();
            setState(fail, "Planning");
            return;
        }

        openPos = walker.closestPart();
        afterOpen = next;
        onOpenFail = fail;
        openTicks = 0;
        openedTicks = 0;
        openAttempts = 0;
        clickOpen();
        setState(State.OPENING, "Opening container");
    }

    private void clickOpen() {
        BlockPos pos = openPos;
        openAttempts++;
        Rotations.rotate(Rotations.getYaw(pos), Rotations.getPitch(pos), () ->
            BlockUtils.interact(new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false), InteractionHand.MAIN_HAND, true));
    }

    private void opening() {
        if (mc.player.containerMenu != mc.player.inventoryMenu) {
            // Give the server a few ticks to send the contents.
            if (++openedTicks >= 4) setState(afterOpen, status);
            return;
        }

        if (++openTicks > openTimeout.get()) {
            if (openAttempts < 3) {
                openTicks = 0;
                clickOpen();
                return;
            }
            if (target == null) {
                error("Could not open the ender chest at %s. Make sure nothing solid is on top of it.", SharedState.key(openPos));
                toggle();
                return;
            }
            warning("Could not open the container at %s (blocked?), skipping it.", SharedState.key(openPos));
            localSkip.put(target.key(), System.currentTimeMillis() + 300_000);
            releaseTarget();
            setState(onOpenFail, "Planning");
        }
    }

    // ------------------------------------------------------------------ claims

    private boolean claim(StashContainer c) {
        if (coordination.get() != Coordination.SharedFile) return true;
        String me = me();
        String key = c.key();
        long until = System.currentTimeMillis() + claimSeconds.get() * 1000L;
        return shared().update(d -> {
            SharedState.Claim existing = d.claims.get(key);
            if (existing != null && !existing.owner.equals(me)) return false;
            d.claims.put(key, new SharedState.Claim(me, until));
            return true;
        });
    }

    private void releaseTarget() {
        if (target != null && coordination.get() == Coordination.SharedFile) {
            String me = me();
            String key = target.key();
            shared().update(d -> {
                SharedState.Claim c = d.claims.get(key);
                if (c != null && c.owner.equals(me)) d.claims.remove(key);
                return null;
            });
        }
        target = null;
    }

    // ------------------------------------------------------------------ inventory helpers

    private static int containerSize(AbstractContainerMenu menu) {
        return menu.slots.size() - 36;
    }

    private static int menuFreePlayerSlots(AbstractContainerMenu menu, int size) {
        int free = 0;
        for (int i = size; i < size + 36; i++) if (!menu.getSlot(i).hasItem()) free++;
        return free;
    }

    private static int menuUsedPlayerSlots(AbstractContainerMenu menu, int size) {
        return 36 - menuFreePlayerSlots(menu, size);
    }

    /** Free slots in the main inventory + hotbar (armour and offhand are ignored). */
    private int inventoryFreeSlots() {
        int free = 0;
        for (int i = 0; i < 36; i++) if (mc.player.getInventory().getItem(i).isEmpty()) free++;
        return free;
    }

    private int inventoryUsedSlots() {
        return 36 - inventoryFreeSlots();
    }

    /** The item type of the first non-empty inventory slot, or null when the inventory is empty. */
    private String nextInventoryKey() {
        for (int i = 0; i < 36; i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (!s.isEmpty()) return itemKey(s.getItem());
        }
        return null;
    }

    private boolean hasSpaceFor(AbstractContainerMenu menu, int size, ItemStack stack) {
        for (int i = 0; i < size; i++) {
            ItemStack s = menu.getSlot(i).getItem();
            if (s.isEmpty()) return true;
            if (ItemStack.isSameItemSameComponents(s, stack) && s.getCount() < s.getMaxStackSize()) return true;
        }
        return false;
    }

    private String majorityKey(AbstractContainerMenu menu, int size) {
        Map<String, Integer> counts = new HashMap<>();
        for (int i = 0; i < size; i++) {
            ItemStack s = menu.getSlot(i).getItem();
            if (!s.isEmpty()) counts.merge(itemKey(s.getItem()), 1, Integer::sum);
        }
        return counts.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
    }

    public String itemKey(Item item) {
        if (groupShulkers.get() && isShulker(item)) return "shulker_box (any colour)";
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    public static boolean isShulker(Item item) {
        return Block.byItem(item) instanceof ShulkerBoxBlock;
    }

    private boolean isPickupContainer(BlockEntity be) {
        if (be instanceof ChestBlockEntity) return takeChests.get();
        if (be instanceof BarrelBlockEntity) return takeBarrels.get();
        if (be instanceof ShulkerBoxBlockEntity) return takeShulkers.get();
        if (be instanceof HopperBlockEntity) return takeHoppers.get();
        if (be instanceof DispenserBlockEntity) return takeDispensers.get();
        return false;
    }

    private boolean isDropoffContainer(BlockEntity be) {
        if (be instanceof ChestBlockEntity) return true;
        if (be instanceof BarrelBlockEntity) return dropBarrels.get();
        return false;
    }

    private void closeContainer() {
        if (mc.player != null && mc.player.containerMenu != mc.player.inventoryMenu) {
            mc.player.closeContainer();
        }
    }

    private String me() {
        return mc.player != null ? mc.player.getName().getString() : "unknown";
    }

    private void setState(State s, String text) {
        state = s;
        status = text;
    }

    @Override
    public String getInfoString() {
        return state.name().toLowerCase().replace('_', ' ');
    }

    // ------------------------------------------------------------------ render

    private static final Color PICKUP = new Color(80, 220, 120, 255);
    private static final Color PICKUP_SIDE = new Color(80, 220, 120, 20);
    private static final Color DROPOFF = new Color(80, 150, 255, 255);
    private static final Color DROPOFF_SIDE = new Color(80, 150, 255, 20);
    private static final Color CONTAINER = new Color(255, 220, 60, 255);
    private static final Color CONTAINER_SIDE = new Color(255, 220, 60, 30);
    private static final Color DONE = new Color(120, 120, 120, 255);
    private static final Color TARGET = new Color(255, 255, 255, 255);
    private static final Color TARGET_SIDE = new Color(255, 255, 255, 50);
    private static final Color HOPPER = new Color(255, 80, 80, 255);

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (!render.get()) return;

        if (pickupArea().isSet()) event.renderer.box(pickupArea().box(), PICKUP_SIDE, PICKUP, ShapeMode.Lines, 0);
        if (dropoffArea().isSet()) event.renderer.box(dropoffArea().box(), DROPOFF_SIDE, DROPOFF, ShapeMode.Lines, 0);

        SharedState.Data data = shared().view();
        for (StashContainer c : lastPickupScan) {
            boolean empty = data.emptyUntil.containsKey(c.key());
            Color line = c.fed() ? HOPPER : empty ? DONE : CONTAINER;
            for (BlockPos p : c.parts()) event.renderer.box(p, CONTAINER_SIDE, line, ShapeMode.Lines, 0);
        }
        for (StashContainer c : lastDropoffScan) {
            Color line = c.drained() ? HOPPER : DROPOFF;
            for (BlockPos p : c.parts()) event.renderer.box(p, DROPOFF_SIDE, line, ShapeMode.Lines, 0);
        }
        if (isActive() && target != null) {
            for (BlockPos p : target.parts()) event.renderer.box(p, TARGET_SIDE, TARGET, ShapeMode.Both, 0);
        }
    }
}
