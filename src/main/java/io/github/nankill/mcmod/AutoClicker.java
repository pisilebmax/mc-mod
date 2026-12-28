package io.github.nankill.mcmod;

import java.util.Random;
import net.minecraft.client.MinecraftClient;

public final class AutoClicker {
    private static final Random RANDOM = new Random();
    private boolean enabled = false;
    private long lastPressTime = 0L;
    private boolean pressed = false;
    private long nextDelay = 500L;

    public boolean isEnabled() {
        return enabled;
    }

    public void toggle(MinecraftClient client) {
        enabled = !enabled;
        if (enabled) {
            lastPressTime = 0L;
            pressed = false;
            nextDelay = computeDelay();
            sendActionBar(client, "§a[mc-mod] Auto-clicker: ON");
            MessageLogger.log("AUTOCLICKER", "Toggled ON");
        } else {
            releaseKey(client);
            sendActionBar(client, "§c[mc-mod] Auto-clicker: OFF");
            MessageLogger.log("AUTOCLICKER", "Toggled OFF");
        }
    }

    public void onDisconnect() {
        if (enabled) {
            MessageLogger.log("AUTOCLICKER", "Disabled on disconnect");
        }
        enabled = false;
        pressed = false;
        releaseKey(MinecraftClient.getInstance());
    }

    public void onClientTick(MinecraftClient client) {
        if (!enabled || client == null || client.player == null || client.options == null) return;

        long now = System.currentTimeMillis();

        if (pressed) {
            if (now - lastPressTime >= 50L) {
                releaseKey(client);
                pressed = false;
            }
        } else {
            if (now - lastPressTime >= nextDelay) {
                pressKey(client);
                pressed = true;
                lastPressTime = now;
                nextDelay = computeDelay();
            }
        }
    }

    private void pressKey(MinecraftClient client) {
        if (client.options == null || client.options.attackKey == null) return;
        client.options.attackKey.setPressed(true);
    }

    private void releaseKey(MinecraftClient client) {
        if (client == null || client.options == null || client.options.attackKey == null) return;
        client.options.attackKey.setPressed(false);
    }

    private long computeDelay() {
        int base = McModClient.CONFIG != null ? McModClient.CONFIG.autoClickerIntervalMs : 500;
        int percent = McModClient.CONFIG != null ? McModClient.CONFIG.autoClickerRandomPercent : 20;
        if (base < 50) base = 50;
        if (base > 5000) base = 5000;
        if (percent < 0) percent = 0;
        if (percent > 100) percent = 100;

        long variance = (long) (base * (percent / 100.0));
        long min = Math.max(50L, base - variance);
        long max = base + variance;

        if (max <= min) return min;
        return min + RANDOM.nextInt((int) (max - min + 1));
    }

    private void sendActionBar(MinecraftClient client, String text) {
        if (client == null || client.player == null) return;
        client.player.sendMessage(net.minecraft.text.Text.literal(text), true);
    }
}
