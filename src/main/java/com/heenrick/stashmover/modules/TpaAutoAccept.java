package com.heenrick.stashmover.modules;

import com.heenrick.stashmover.StashMoverAddon;
import meteordevelopment.meteorclient.events.game.ReceiveMessageEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.settings.StringListSetting;
import meteordevelopment.meteorclient.settings.StringSetting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.orbit.EventHandler;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Locale;
import java.util.Queue;

/**
 * Turn this on for the account that stands at the DROPOFF. It accepts /tpa requests from your bots.
 */
public class TpaAutoAccept extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<List<String>> bots = sgGeneral.add(new StringListSetting.Builder()
        .name("bot-names").description("Exact names of your bot accounts. Only these get accepted.")
        .build());

    private final Setting<String> keyword = sgGeneral.add(new StringSetting.Builder()
        .name("request-keyword").description("A word that is in the server's 'X wants to teleport to you' message.")
        .defaultValue("teleport").build());

    private final Setting<String> acceptCommand = sgGeneral.add(new StringSetting.Builder()
        .name("accept-command").description("Command to accept. {player} is replaced by the bot's name. On 6b6t this is usually /tpy {player}; on many other servers it is /tpaccept {player}.")
        .defaultValue("/tpy {player}").build());

    private final Setting<Integer> delay = sgGeneral.add(new IntSetting.Builder()
        .name("delay").description("Ticks to wait before accepting (20 = 1 second).")
        .defaultValue(10).range(0, 200).sliderRange(0, 60).build());

    private final Queue<String> pending = new ArrayDeque<>();
    private int timer;

    public TpaAutoAccept() {
        super(StashMoverAddon.CATEGORY, "tpa-auto-accept", "Use on the account at the DROPOFF: accepts /tpa from your stash mover bots.");
    }

    @Override
    public void onActivate() {
        pending.clear();
        if (bots.get().isEmpty()) warning("Add your bot names to 'bot-names' or nothing will be accepted.");
    }

    @EventHandler
    private void onMessage(ReceiveMessageEvent event) {
        String text = event.getMessage().getString();
        String lower = text.toLowerCase(Locale.ROOT);
        if (!lower.contains(keyword.get().toLowerCase(Locale.ROOT))) return;

        // Ignore private messages, so nobody can trick us by whispering the keyword.
        if (lower.contains("whispers") || lower.contains("-> me") || lower.startsWith("<")) return;

        for (String bot : bots.get()) {
            String name = bot.trim();
            if (name.isEmpty()) continue;
            // Match the whole word so "Bot1" does not match "Bot12".
            if (text.matches("(?s).*(^|[^A-Za-z0-9_])" + java.util.regex.Pattern.quote(name) + "([^A-Za-z0-9_]|$).*")) {
                if (!pending.contains(name)) pending.add(name);
                if (timer <= 0) timer = delay.get();
                return;
            }
        }
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (pending.isEmpty() || mc.player == null) return;
        if (timer > 0) {
            timer--;
            return;
        }
        String name = pending.poll();
        ChatUtils.sendPlayerMsg(acceptCommand.get().replace("{player}", name), false);
        info("Accepted teleport from %s.", name);
        timer = delay.get();
    }
}
