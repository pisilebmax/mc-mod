package io.github.nankill.mcmod;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.registry.RegistryKey;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

public final class FishingBot {
    private static final Pattern RARITY_PATTERN = Pattern.compile("([0-9]+(?:\\.[0-9]+)?)cm\\s*\\|\\s*([A-Z]+)");
    private static final long SIREN_PAUSE_MS = 1500L;
    private static final long TIMEOUT_WAITING_BITE_MS = 60_000L;
    private static final long TIMEOUT_WAITING_HOOK_MS = 3_000L;
    private static final long TIMEOUT_PREPARE_REEL_MS = 3_000L;
    private static final long TIMEOUT_COUNTDOWN_MS = 10_000L;
    private static final long TIMEOUT_REELING_MS = 20_000L;
    private static final int CAST_ATTEMPT_LIMIT = 100;

    private enum State {
        IDLE, CASTING, WAITING_BITE, WAITING_HOOK, PREPARE_REEL, COUNTDOWN, REELING, SWITCH_HOTBAR
    }

    private State state = State.IDLE;
    private boolean enabled = false;
    private long stateStartTime = 0L;
    private long lastSirenTime = 0L;
    private long lastReelClickTime = 0L;
    private RegistryKey<World> lastDimension = null;
    private int castAttempts = 0;

    public boolean isEnabled() {
        return enabled;
    }

    public String getStateName() {
        return state.name();
    }

    public void toggle(MinecraftClient client) {
        enabled = !enabled;
        if (enabled) {
            transition(State.CASTING, System.currentTimeMillis());
            sendActionBar(client, "§a[mc-mod] Fishing bot: ON");
            MessageLogger.log("FISHING", "Bot toggled ON");
        } else {
            state = State.IDLE;
            sendActionBar(client, "§c[mc-mod] Fishing bot: OFF");
            MessageLogger.log("FISHING", "Bot toggled OFF");
        }
    }

    public void disable(MinecraftClient client) {
        if (!enabled) return;
        enabled = false;
        state = State.IDLE;
        sendActionBar(client, "§c[mc-mod] Fishing bot: OFF (auto)");
        MessageLogger.log("FISHING", "Bot auto-disabled");
    }

    public void onDisconnect() {
        if (enabled) {
            MessageLogger.log("FISHING", "Bot disabled on disconnect");
        }
        enabled = false;
        state = State.IDLE;
        lastDimension = null;
        castAttempts = 0;
    }

    public void onClientTick(MinecraftClient client) {
        if (client == null || client.player == null || client.world == null) return;

        RegistryKey<World> currentDim = client.world.getRegistryKey();
        if (enabled && lastDimension != null && !lastDimension.equals(currentDim)) {
            disable(client);
            lastDimension = currentDim;
            return;
        }
        lastDimension = currentDim;

        if (enabled && client.player.isDead()) {
            disable(client);
            return;
        }

        if (!enabled) return;

        long now = System.currentTimeMillis();
        switch (state) {
            case IDLE:
                state = State.CASTING;
                stateStartTime = now;
                break;
            case CASTING:
                handleCasting(client, now);
                break;
            case WAITING_BITE:
                if (now - stateStartTime > TIMEOUT_WAITING_BITE_MS) {
                    transition(State.CASTING, now);
                }
                break;
            case WAITING_HOOK:
                if (now - stateStartTime > TIMEOUT_WAITING_HOOK_MS) {
                    transition(State.CASTING, now);
                }
                break;
            case PREPARE_REEL:
                if (now - stateStartTime > TIMEOUT_PREPARE_REEL_MS) {
                    transition(State.CASTING, now);
                }
                break;
            case COUNTDOWN:
                if (now - stateStartTime > TIMEOUT_COUNTDOWN_MS) {
                    transition(State.CASTING, now);
                }
                break;
            case REELING:
                handleReeling(client, now);
                break;
            case SWITCH_HOTBAR:
                int delay = McModClient.CONFIG != null ? McModClient.CONFIG.fishingSwitchDelayMs : 2000;
                if (now - stateStartTime >= delay) {
                    switchHotbar(client, 0);
                    transition(State.CASTING, now);
                }
                break;
        }
    }

    private void handleCasting(MinecraftClient client, long now) {
        if (!holdingRod(client)) {
            castAttempts++;
            if (castAttempts > CAST_ATTEMPT_LIMIT) {
                disable(client);
            }
            return;
        }
        castAttempts = 0;
        doRightClick(client);
        transition(State.WAITING_BITE, now);
        MessageLogger.log("FISHING", "Cast sent");
    }

    private void handleReeling(MinecraftClient client, long now) {
        if (now - stateStartTime > TIMEOUT_REELING_MS) {
            transition(State.CASTING, now);
            return;
        }
        if (now - lastSirenTime < SIREN_PAUSE_MS) {
            return;
        }
        long reelInterval = McModClient.CONFIG != null ? McModClient.CONFIG.fishingReelIntervalMs : 60L;
        if (reelInterval < 40L) reelInterval = 40L;
        if (reelInterval > 100L) reelInterval = 100L;
        if (now - lastReelClickTime >= reelInterval) {
            doRightClick(client);
            lastReelClickTime = now;
        }
    }

    public void onTitle(String title) {
        if (!enabled || title == null) return;
        long now = System.currentTimeMillis();

        if (title.contains("SIREN'S SONG")) {
            lastSirenTime = now;
            MessageLogger.log("FISHING", "Siren detected - pausing");
            return;
        }

        if (title.contains("IT GOT AWAY")) {
            MessageLogger.log("FISHING", "Fail: IT GOT AWAY");
            transition(State.CASTING, now);
            return;
        }

        if (state == State.WAITING_BITE
                && (title.contains("SOMETHING'S PULLING")
                || title.contains("BITE")
                || title.contains("FISH ON!")
                || title.contains("STRIKE!"))) {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client != null && client.player != null) {
                doRightClick(client);
                transition(State.WAITING_HOOK, now);
                MessageLogger.log("FISHING", "Bite detected, hook sent");
            }
            return;
        }

        if (title.contains("HOOKED!")
                && (state == State.WAITING_HOOK || state == State.WAITING_BITE)) {
            transition(State.PREPARE_REEL, now);
            return;
        }

        if (title.contains("FISH HOOKED!")
                && (state == State.PREPARE_REEL || state == State.WAITING_HOOK || state == State.WAITING_BITE)) {
            transition(State.COUNTDOWN, now);
            return;
        }

        if (title.contains("REEL IT IN!")
                && (state == State.COUNTDOWN || state == State.PREPARE_REEL
                || state == State.WAITING_HOOK || state == State.WAITING_BITE)) {
            transition(State.REELING, now);
            return;
        }
    }

    public void onSubtitle(String subtitle) {
        if (!enabled || subtitle == null) return;
        long now = System.currentTimeMillis();

        if (subtitle.contains("DO NOT SNEAK")) {
            lastSirenTime = now;
            return;
        }

        if (state == State.REELING) {
            Matcher m = RARITY_PATTERN.matcher(subtitle);
            if (m.find()) {
                String rarity = m.group(2).toUpperCase();
                MinecraftClient client = MinecraftClient.getInstance();
                if (client != null && client.player != null) {
                    handleCatch(client, rarity, now);
                }
            }
        }
    }

    private void handleCatch(MinecraftClient client, String rarity, long now) {
        boolean isSwitchRarity = rarity.equals("JUNK")
                || rarity.equals("VANILLA")
                || rarity.equals("COMMON")
                || rarity.equals("RARE")
                || rarity.equals("BAIT");

        if (isSwitchRarity) {
            int configured = McModClient.CONFIG != null ? McModClient.CONFIG.fishingHotbarSwitchSlot : 2;
            int switchSlot = Math.max(0, Math.min(8, configured - 1));
            switchHotbar(client, switchSlot);
            transition(State.SWITCH_HOTBAR, now);
            MessageLogger.log("FISHING", "Catch: " + rarity + " - switching hotbar");
        } else {
            transition(State.CASTING, now);
            MessageLogger.log("FISHING", "Catch: " + rarity + " - staying");
        }
    }

    private void transition(State newState, long now) {
        state = newState;
        stateStartTime = now;
        castAttempts = 0;
    }

    private boolean holdingRod(MinecraftClient client) {
        if (client.player == null) return false;
        return client.player.getMainHandStack().isOf(Items.FISHING_ROD);
    }

    private void doRightClick(MinecraftClient client) {
        if (client.player == null || client.interactionManager == null) return;
        client.interactionManager.interactItem(client.player, Hand.MAIN_HAND);
    }

    private void switchHotbar(MinecraftClient client, int slot) {
        if (client.player == null || slot < 0 || slot > 8) return;
        client.player.getInventory().setSelectedSlot(slot);
        if (client.getNetworkHandler() != null) {
            client.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(slot));
        }
    }

    private void sendActionBar(MinecraftClient client, String text) {
        if (client == null || client.player == null) return;
        client.player.sendMessage(Text.literal(text), true);
    }
}
