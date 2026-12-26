package io.github.nankill.mcmod;

import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

public final class HudOverlay {
    private static final long LOGGER_LIVE_THRESHOLD_MS = 10_000L;
    private static final long CHECK_INTERVAL_MS = 1000L;
    private static long lastFileSize = -1L;
    private static long lastGrowthTime = 0L;
    private static long lastCheckTime = 0L;

    private HudOverlay() {}

    public static void register() {
        HudElementRegistry.addLast(
                Identifier.of("mcmod", "hud_overlay"),
                (context, tickCounter) -> onRender(context)
        );
    }

    private static void onRender(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null || client.options.hudHidden) return;

        // HUD cuma muncul kalau fishing bot ON
        if (McModClient.FISHING_BOT == null || !McModClient.FISHING_BOT.isEnabled()) return;

        updateLoggerStats();

        boolean loggerLive = System.currentTimeMillis() - lastGrowthTime < LOGGER_LIVE_THRESHOLD_MS;
        boolean afkOn = McModClient.ALERT_CONTROLLER != null && McModClient.ALERT_CONTROLLER.isAfkModeEnabled();

        TextRenderer tr = client.textRenderer;
        int rightEdge = context.getScaledWindowWidth() - 5;
        int y = 5;
        int lineHeight = 10;

        String fishingText = "Fishing: ON [" + McModClient.FISHING_BOT.getStateName() + "]";
        drawRightAligned(context, tr, fishingText, rightEdge, y, 0xFF00FF00);
        y += lineHeight;

        String afkText = "AFK: " + (afkOn ? "ON" : "OFF");
        drawRightAligned(context, tr, afkText, rightEdge, y, afkOn ? 0xFF00FF00 : 0xFFAAAAAA);
        y += lineHeight;

        String loggerText = "Logger: " + (loggerLive ? "LIVE" : "IDLE");
        drawRightAligned(context, tr, loggerText, rightEdge, y, loggerLive ? 0xFF00FF00 : 0xFFAAAAAA);
    }

    private static void updateLoggerStats() {
        long now = System.currentTimeMillis();
        if (now - lastCheckTime < CHECK_INTERVAL_MS) return;
        lastCheckTime = now;
        try {
            Path logPath = FabricLoader.getInstance().getGameDir()
                    .resolve("logs")
                    .resolve("mcmod-messages.log");
            if (!Files.exists(logPath)) return;
            long size = Files.size(logPath);
            if (size != lastFileSize) {
                lastFileSize = size;
                lastGrowthTime = now;
            }
        } catch (Exception ignored) {
        }
    }

    private static void drawRightAligned(DrawContext context, TextRenderer tr, String text, int rightX, int y, int color) {
        int width = tr.getWidth(text);
        context.drawText(tr, text, rightX - width, y, color, true);
    }
}
