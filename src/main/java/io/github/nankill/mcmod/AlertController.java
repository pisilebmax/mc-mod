package io.github.nankill.mcmod;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.message.SignedMessage;
import net.minecraft.text.Text;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class AlertController {
    private static final Pattern SKILL_LEVEL_PATTERN = Pattern.compile("([A-Za-z ]+)\\s+Level\\s+Up", Pattern.CASE_INSENSITIVE);
    
    private final ModConfig config;
    private final SessionState sessionState;
    private final WebhookService webhookService;

    private boolean afkMode = false;
    private long afkStartTime = 0L;

    private String lastTitle = "";
    private String pendingTitle = null;
    private String lastSubtitle = "";
    private long lastSubtitleTime = 0L;
    private long titleReceivedAt = 0L;
    private static final long SUBTITLE_WAIT_TIMEOUT_MS = 1500L;

    public AlertController(ModConfig config, SessionState sessionState, WebhookService webhookService) {
        this.config = config;
        this.sessionState = sessionState;
        this.webhookService = webhookService;
    }

    public boolean isAfkMode() {
        return afkMode;
    }

    public void toggleAfkMode() {
        afkMode = !afkMode;
        if (afkMode) {
            afkStartTime = System.currentTimeMillis();
            MessageLogger.log("AFK", "AFK mode enabled");
        } else {
            MessageLogger.log("AFK", "AFK mode disabled");
        }
    }

    public void onClientTick(MinecraftClient client) {
        if (client == null || client.player == null) return;

        long now = System.currentTimeMillis();

        // kalau title sudah masuk tapi subtitle belum dateng dalam batas waktu,
        // tembak alert title aja tanpa subtitle
        if (pendingTitle != null && now - titleReceivedAt > SUBTITLE_WAIT_TIMEOUT_MS) {
            String title = pendingTitle;
            pendingTitle = null;
            fireTitleAlert(title, null);
        }

        if (afkMode && config.enableAfkHealthcheck) {
            long elapsed = now - afkStartTime;
            long interval = config.afkHealthcheckIntervalMinutes * 60_000L;
            if (interval > 0 && elapsed >= interval) {
                afkStartTime = now;
                WebhookPayload payload = WebhookPayload.afkHealthcheck(config, sessionState, client, elapsed);
                if (!payload.isEmpty()) webhookService.enqueue(payload);
            }
        }
    }

    public void onJoin(MinecraftClient client) {
        afkMode = false;
        pendingTitle = null;
        lastTitle = "";
        lastSubtitle = "";
    }

    public void onDisconnect() {
        afkMode = false;
        pendingTitle = null;
        lastTitle = "";
        lastSubtitle = "";
    }

    public void onChatMessage(Text message, SignedMessage signedMessage) {
        if (message == null) return;
        String raw = message.getString();
        if (raw == null || raw.isBlank()) return;

        // alert kalau ada player lain yang nyebut nama kita di chat
        if (config.enableMentionAlert && sessionState.playerName() != null) {
            String playerName = sessionState.playerName();
            if (!playerName.equals("unknown") && raw.contains(playerName)) {
                WebhookPayload payload = WebhookPayload.mentionAlert(config, sessionState, raw);
                if (!payload.isEmpty()) webhookService.enqueue(payload);
            }
        }
    }

    public void onGameMessage(Text message, boolean overlay) {
        if (message == null) return;
        String raw = message.getString();
        if (raw == null || raw.isBlank()) return;

        long now = System.currentTimeMillis();

        // deteksi title & subtitle dari game message
        // di Fabric 1.21.11, title dan subtitle juga lewat ClientReceiveMessageEvents.GAME
        // dengan overlay = true (action bar) atau title packet
        if (overlay) {
            // action bar / subtitle
            handleSubtitle(raw, now);
        } else {
            // game message biasa (chat server)
            handleGameMessage(raw, now);
        }
    }

    public void onSubtitleMessage(Text subtitle) {
        if (subtitle == null) return;
        String raw = subtitle.getString();
        if (raw == null || raw.isBlank()) return;

        handleSubtitle(raw, System.currentTimeMillis());
    }

    private void handleSubtitle(String raw, long now) {
        lastSubtitle = raw;
        lastSubtitleTime = now;

        if (pendingTitle != null) {
            String title = pendingTitle;
            pendingTitle = null;
            fireTitleAlert(title, raw);
        }
    }

    private void handleGameMessage(String raw, long now) {
        // deteksi title packet yang dikirim sebagai game message
        if (raw.contains("Title") || raw.contains("Subtitle")) {
            // heuristik: kalau raw ini kelihatan seperti title, simpan sebagai pending
            if (pendingTitle == null) {
                pendingTitle = raw;
                titleReceivedAt = now;
            }
        }

        // deteksi skill level up
        if (config.enableSkillLevelAlert) {
            Matcher matcher = SKILL_LEVEL_PATTERN.matcher(raw);
            if (matcher.find()) {
                String skillName = matcher.group(1).trim();
                String levelInfo = extractLevelInfo(raw);
                WebhookPayload payload = WebhookPayload.skillLevelUp(config, sessionState, skillName, levelInfo);
                if (!payload.isEmpty()) webhookService.enqueue(payload);
            }
        }
    }

    private String extractLevelInfo(String raw) {
        // cari angka level di string, misalnya "Mining Level Up 25" atau "Mining Level Up!"
        Pattern levelPattern = Pattern.compile("(\\d+)");
        Matcher m = levelPattern.matcher(raw);
        if (m.find()) {
            return m.group(1);
        }
        return null;
    }

    private void fireTitleAlert(String title, String subtitle) {
        if (!config.enableTitleAlert) return;
        WebhookPayload payload = WebhookPayload.titleAlert(config, sessionState, title, subtitle);
        if (!payload.isEmpty()) webhookService.enqueue(payload);
    }
}
