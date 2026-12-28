package io.github.nankill.mcmod;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.registry.RegistryKey;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

public final class FishingBot {
    private static final Pattern RARITY_PATTERN = Pattern.compile("([0-9]+(?:\\.[0-9]+)?)cm\\s*\\|\\s*([A-Z]+)");
    private static final long SIREN_PAUSE_MS = 1500L;
    private static final long TIMEOUT_WAITING_HOOK_MS = 3_000L;
    private static final long TIMEOUT_PREPARE_REEL_MS = 3_000L;
    private static final long TIMEOUT_COUNTDOWN_MS = 10_000L;
    private static final long TIMEOUT_REELING_MS = 20_000L;
    private static final long BOBBER_LOST_GRACE_MS = 2_000L;
    private static final long REELING_BOBBER_LOST_GRACE_MS = 3_000L;
    private static final long CAST_FAIL_GRACE_MS = 2_000L;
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
    private boolean bobberWasDetected = false;
    private String hookedRarity = null;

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
            bobberWasDetected = false;
            hookedRarity = null;
            sendActionBar(client, "§a[mc-mod] Fishing bot: ON");
            MessageLogger.log("FISHING", "Bot toggled ON");
        } else {
            state = State.IDLE;
            bobberWasDetected = false;
            hookedRarity = null;
            sendActionBar(client, "§c[mc-mod] Fishing bot: OFF");
            MessageLogger.log("FISHING", "Bot toggled OFF");
        }
    }

    public void disable(MinecraftClient client) {
        if (!enabled) return;
        enabled = false;
        state = State.IDLE;
        bobberWasDetected = false;
        hookedRarity = null;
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
        bobberWasDetected = false;
        hookedRarity = null;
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

        if (state == State.WAITING_BITE) {
            if (client.player.fishHook != null) {
                if (!bobberWasDetected) {
                    MessageLogger.log("FISHING", "Bobber detected");
                    bobberWasDetected = true;
                }
            } else if (bobberWasDetected && now - stateStartTime > BOBBER_LOST_GRACE_MS) {
                MessageLogger.log("FISHING", "Bobber lost - recasting");
                transition(State.CASTING, now);
                bobberWasDetected = false;
                return;
            }
        }

        if (state == State.REELING) {
            if (client.player.fishHook != null) {
                bobberWasDetected = true;
            } else if (bobberWasDetected && now - stateStartTime > REELING_BOBBER_LOST_GRACE_MS) {
                boolean holdingRod = client.player.getMainHandStack().isOf(Items.FISHING_ROD);
                if (!holdingRod) {
                    MessageLogger.log("FISHING", "Bobber lost in REELING (not holding rod) - force slot 1 + recast");
                    switchHotbar(client, 0);
                    transition(State.CASTING, now);
                } else if (hookedRarity != null) {
                    MessageLogger.log("FISHING", "Bobber lost in REELING - catch with " + hookedRarity);
                    handleCatch(client, hookedRarity, now);
                    hookedRarity = null;
                } else {
                    MessageLogger.log("FISHING", "Bobber lost in REELING - recasting");
                    transition(State.CASTING, now);
                }
                bobberWasDetected = false;
                return;
            }
        }

        switch (state) {
            case IDLE:
                state = State.CASTING;
                stateStartTime = now;
                break;
            case CASTING:
                handleCasting(client, now);
                break;
            case WAITING_BITE:
                long waitTimeout = McModClient.CONFIG != null ? McModClient.CONFIG.fishingWaitBiteTimeoutMs : 25000L;
                if (waitTimeout < 10_000L) waitTimeout = 10_000L;
                if (waitTimeout > 60_000L) waitTimeout = 60_000L;
                if (now - stateStartTime > waitTimeout) {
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
            if (castAttempts == 5) {
                MessageLogger.log("FISHING", "Cast fail 5x - forcing slot 1");
                switchHotbar(client, 0);
            }
            if (castAttempts > CAST_ATTEMPT_LIMIT) {
                disable(client);
            }
            return;
        }
        castAttempts = 0;
        doCast(client);
        transition(State.WAITING_BITE, now);
        bobberWasDetected = false;
        hookedRarity = null;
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
            doCast(client);
            lastReelClickTime = now;
        }
    }

    public void onGameMessage(String message) {
        if (!enabled || message == null) return;
        long now = System.currentTimeMillis();

        boolean castFail = message.contains("You do not meet the requirements to use this item")
                || message.contains("You can't use that here")
                || message.contains("You cannot fish here")
                || message.contains("You are too far away");

        if (castFail && state == State.WAITING_BITE && now - stateStartTime < CAST_FAIL_GRACE_MS) {
            MessageLogger.log("FISHING", "Cast failed - disabling bot");
            disable(MinecraftClient.getInstance());
            return;
        }

        if (message.startsWith("Target:") || message.startsWith("TARGET:")) {
            String rarity = message.substring(message.indexOf(':') + 1).trim().toUpperCase();
            if (!rarity.isEmpty()) {
                hookedRarity = rarity;
                MessageLogger.log("FISHING", "Hooked rarity tracked: " + rarity);
                if (isSwitchRarity(rarity)) {
                    int configured = McModClient.CONFIG != null ? McModClient.CONFIG.fishingHotbarSwitchSlot : 2;
                    int switchSlot = Math.max(0, Math.min(8, configured - 1));
                    switchHotbar(MinecraftClient.getInstance(), switchSlot);
                    MessageLogger.log("FISHING", "Early switch to slot " + (switchSlot + 1));
                }
            }
            return;
        }

        if (message.startsWith("STREAK!") && state == State.REELING && hookedRarity != null) {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client != null && client.player != null) {
                MessageLogger.log("FISHING", "Catch via STREAK chat: " + hookedRarity);
                handleCatch(client, hookedRarity, now);
                hookedRarity = null;
            }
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
            MessageLogger.log("FISHING", "Fail: IT GOT AWAY - force slot 1 + recast");
            switchHotbar(MinecraftClient.getInstance(), 0);
            transition(State.CASTING, now);
            bobberWasDetected = false;
            hookedRarity = null;
            return;
        }

        if (state == State.WAITING_BITE
                && (title.contains("SOMETHING'S PULLING")
                || title.contains("BITE")
                || title.contains("FISH ON!")
                || title.contains("STRIKE!"))) {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client != null && client.player != null) {
                doCast(client);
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
                    hookedRarity = null;
                }
            }
        }
    }

    private boolean isSwitchRarity(String rarity) {
        return rarity.equals("JUNK")
                || rarity.equals("VANILLA")
                || rarity.equals("COMMON")
                || rarity.equals("BAIT");
    }

    private void handleCatch(MinecraftClient client, String rarity, long now) {
        if (isSwitchRarity(rarity)) {
            int configured = McModClient.CONFIG != null ? McModClient.CONFIG.fishingHotbarSwitchSlot : 2;
            int switchSlot = Math.max(0, Math.min(8, configured - 1));
            switchHotbar(client, switchSlot);
            transition(State.SWITCH_HOTBAR, now);
            bobberWasDetected = false;
            MessageLogger.log("FISHING", "Catch: " + rarity + " - switching hotbar to slot " + (switchSlot + 1));
        } else {
            transition(State.CASTING, now);
            bobberWasDetected = false;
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

    private void doCast(MinecraftClient client) {
        if (client.player == null || client.interactionManager == null) return;
        client.interactionManager.interactItem(client.player, Hand.MAIN_HAND);
    }

    private void switchHotbar(MinecraftClient client, int slot) {
        if (client.player == null || slot < 0 || slot > 8) return;
        PlayerInventory inv = client.player.getInventory();
        boolean fieldSet = false;

        try {
            Field f = PlayerInventory.class.getDeclaredField("selectedSlot");
            f.setAccessible(true);
            f.setInt(inv, slot);
            fieldSet = true;
        } catch (Exception ignored) {}

        if (!fieldSet) {
            try {
                Method m = PlayerInventory.class.getMethod("setSelectedSlot", int.class);
                m.invoke(inv, slot);
            } catch (Exception ignored) {}
        }

        try {
            if (client.getNetworkHandler() != null) {
                client.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(slot));
            }
        } catch (Exception ignored) {}
    }

    private void sendActionBar(MinecraftClient client, String text) {
        if (client == null || client.player == null) return;
        client.player.sendMessage(Text.literal(text), true);
    }
}
