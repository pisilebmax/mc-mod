package io.github.nankill.mcmod;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.fabricmc.loader.api.FabricLoader;

public final class ModConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("mc-mod.json");

    public String webhookUrl;
    public boolean enableStartupMessage;
    public boolean enableJoinMessage;
    public boolean enableDisconnectMessage;
    public boolean enableDeathMessage;
    public boolean enableHealthcheck;
    public boolean enableInventoryFullAlert;
    public boolean enableLowDurabilityAlert;
    public boolean enableChatMentionsAlert;
    public boolean enableUnexpectedTeleportAlert;
    public boolean enableServerBroadcastAlert;
    public long healthcheckMinutes;
    public String healthcheckMessage;
    public int inventoryFullCooldownSeconds;
    public int lowDurabilityThresholdPercent;
    public int lowDurabilityThresholdRemaining;
    public int lowDurabilityCooldownSeconds;
    public int teleportDistanceThreshold;
    public int teleportCooldownSeconds;
    public int chatMentionCooldownSeconds;
    public int serverBroadcastCooldownSeconds;
    public List<String> chatMentionKeywords;
    public List<String> serverBroadcastKeywords;

    private ModConfig(String webhookUrl, boolean enableStartupMessage, boolean enableJoinMessage, boolean enableDisconnectMessage, boolean enableDeathMessage, boolean enableHealthcheck, boolean enableInventoryFullAlert, boolean enableLowDurabilityAlert, boolean enableChatMentionsAlert, boolean enableUnexpectedTeleportAlert, boolean enableServerBroadcastAlert, long healthcheckMinutes, String healthcheckMessage, int inventoryFullCooldownSeconds, int lowDurabilityThresholdPercent, int lowDurabilityThresholdRemaining, int lowDurabilityCooldownSeconds, int teleportDistanceThreshold, int teleportCooldownSeconds, int chatMentionCooldownSeconds, int serverBroadcastCooldownSeconds, List<String> chatMentionKeywords, List<String> serverBroadcastKeywords) {
        this.webhookUrl = webhookUrl;
        this.enableStartupMessage = enableStartupMessage;
        this.enableJoinMessage = enableJoinMessage;
        this.enableDisconnectMessage = enableDisconnectMessage;
        this.enableDeathMessage = enableDeathMessage;
        this.enableHealthcheck = enableHealthcheck;
        this.enableInventoryFullAlert = enableInventoryFullAlert;
        this.enableLowDurabilityAlert = enableLowDurabilityAlert;
        this.enableChatMentionsAlert = enableChatMentionsAlert;
        this.enableUnexpectedTeleportAlert = enableUnexpectedTeleportAlert;
        this.enableServerBroadcastAlert = enableServerBroadcastAlert;
        this.healthcheckMinutes = healthcheckMinutes;
        this.healthcheckMessage = healthcheckMessage;
        this.inventoryFullCooldownSeconds = inventoryFullCooldownSeconds;
        this.lowDurabilityThresholdPercent = lowDurabilityThresholdPercent;
        this.lowDurabilityThresholdRemaining = lowDurabilityThresholdRemaining;
        this.lowDurabilityCooldownSeconds = lowDurabilityCooldownSeconds;
        this.teleportDistanceThreshold = teleportDistanceThreshold;
        this.teleportCooldownSeconds = teleportCooldownSeconds;
        this.chatMentionCooldownSeconds = chatMentionCooldownSeconds;
        this.serverBroadcastCooldownSeconds = serverBroadcastCooldownSeconds;
        this.chatMentionKeywords = chatMentionKeywords;
        this.serverBroadcastKeywords = serverBroadcastKeywords;
    }

    public static ModConfig load() {
        try {
            if (!Files.exists(CONFIG_PATH)) {
                ModConfig defaults = defaults();
                defaults.save();
                return defaults;
            }
            try (Reader reader = Files.newBufferedReader(CONFIG_PATH, StandardCharsets.UTF_8)) {
                ModConfigFile file = GSON.fromJson(reader, ModConfigFile.class);
                if (file == null) {
                    ModConfig defaults = defaults();
                    defaults.save();
                    return defaults;
                }
                ModConfig config = file.toConfig();
                config.validate();
                return config;
            }
        } catch (Exception exception) {
            ModLog.warn("Failed to load config, using defaults", exception);
            return defaults();
        }
    }

    public boolean reload() {
        try {
            if (!Files.exists(CONFIG_PATH)) {
                ModLog.warn("Config reload skipped: file missing", null);
                return false;
            }
            try (Reader reader = Files.newBufferedReader(CONFIG_PATH, StandardCharsets.UTF_8)) {
                ModConfigFile file = GSON.fromJson(reader, ModConfigFile.class);
                if (file == null) {
                    ModLog.warn("Config reload skipped: file empty or invalid JSON", null);
                    return false;
                }
                ModConfig fresh = file.toConfig();
                fresh.validate();
                applyFrom(fresh);
                ModLog.info("Config reloaded successfully");
                return true;
            }
        } catch (Exception exception) {
            ModLog.warn("Config reload failed, keeping current values", exception);
            return false;
        }
    }

    private void applyFrom(ModConfig other) {
        this.webhookUrl = other.webhookUrl;
        this.enableStartupMessage = other.enableStartupMessage;
        this.enableJoinMessage = other.enableJoinMessage;
        this.enableDisconnectMessage = other.enableDisconnectMessage;
        this.enableDeathMessage = other.enableDeathMessage;
        this.enableHealthcheck = other.enableHealthcheck;
        this.enableInventoryFullAlert = other.enableInventoryFullAlert;
        this.enableLowDurabilityAlert = other.enableLowDurabilityAlert;
        this.enableChatMentionsAlert = other.enableChatMentionsAlert;
        this.enableUnexpectedTeleportAlert = other.enableUnexpectedTeleportAlert;
        this.enableServerBroadcastAlert = other.enableServerBroadcastAlert;
        this.healthcheckMinutes = other.healthcheckMinutes;
        this.healthcheckMessage = other.healthcheckMessage;
        this.inventoryFullCooldownSeconds = other.inventoryFullCooldownSeconds;
        this.lowDurabilityThresholdPercent = other.lowDurabilityThresholdPercent;
        this.lowDurabilityThresholdRemaining = other.lowDurabilityThresholdRemaining;
        this.lowDurabilityCooldownSeconds = other.lowDurabilityCooldownSeconds;
        this.teleportDistanceThreshold = other.teleportDistanceThreshold;
        this.teleportCooldownSeconds = other.teleportCooldownSeconds;
        this.chatMentionCooldownSeconds = other.chatMentionCooldownSeconds;
        this.serverBroadcastCooldownSeconds = other.serverBroadcastCooldownSeconds;
        this.chatMentionKeywords = other.chatMentionKeywords;
        this.serverBroadcastKeywords = other.serverBroadcastKeywords;
    }

    private static ModConfig defaults() {
        return new ModConfig(
            "",
            true,
            true,
            true,
            true,
            true,
            false,
            false,
            true,
            true,
            true,
            15L,
            "Healthcheck: still connected",
            300,
            0,
            20,
            60,
            32,
            30,
            10,
            30,
            List.of(),
            List.of("restart in", "bảo trì", "bao tri", "maintenance", "reboot", "shutdown")
        );
    }

    private void save() throws IOException {
        Files.createDirectories(Objects.requireNonNull(CONFIG_PATH.getParent()));
        try (Writer writer = Files.newBufferedWriter(CONFIG_PATH, StandardCharsets.UTF_8)) {
            GSON.toJson(toFile(), writer);
        }
    }

    private void validate() {
        if (healthcheckMinutes < 1L) {
            throw new IllegalArgumentException("healthcheckMinutes must be >= 1");
        }
        if (inventoryFullCooldownSeconds < 0 || lowDurabilityCooldownSeconds < 0 || teleportCooldownSeconds < 0 || chatMentionCooldownSeconds < 0 || serverBroadcastCooldownSeconds < 0) {
            throw new IllegalArgumentException("cooldown values must be >= 0");
        }
        if (teleportDistanceThreshold < 1) {
            throw new IllegalArgumentException("teleportDistanceThreshold must be >= 1");
        }
        if (lowDurabilityThresholdPercent < 0 || lowDurabilityThresholdPercent > 100) {
            throw new IllegalArgumentException("lowDurabilityThresholdPercent must be between 0 and 100");
        }
        if (lowDurabilityThresholdRemaining < 0) {
            throw new IllegalArgumentException("lowDurabilityThresholdRemaining must be >= 0");
        }
    }

    private ModConfigFile toFile() {
        return new ModConfigFile(
            webhookUrl,
            enableStartupMessage,
            enableJoinMessage,
            enableDisconnectMessage,
            enableDeathMessage,
            enableHealthcheck,
            enableInventoryFullAlert,
            enableLowDurabilityAlert,
            enableChatMentionsAlert,
            enableUnexpectedTeleportAlert,
            enableServerBroadcastAlert,
            healthcheckMinutes,
            healthcheckMessage,
            inventoryFullCooldownSeconds,
            lowDurabilityThresholdPercent,
            lowDurabilityThresholdRemaining,
            lowDurabilityCooldownSeconds,
            teleportDistanceThreshold,
            teleportCooldownSeconds,
            chatMentionCooldownSeconds,
            serverBroadcastCooldownSeconds,
            chatMentionKeywords,
            serverBroadcastKeywords
        );
    }

    private static final class ModConfigFile {
        private String webhookUrl = "";
        private boolean enableStartupMessage = true;
        private boolean enableJoinMessage = true;
        private boolean enableDisconnectMessage = true;
        private boolean enableDeathMessage = true;
        private boolean enableHealthcheck = true;
        private boolean enableInventoryFullAlert = false;
        private boolean enableLowDurabilityAlert = false;
        private boolean enableChatMentionsAlert = true;
        private boolean enableUnexpectedTeleportAlert = true;
        private boolean enableServerBroadcastAlert = true;
        private long healthcheckMinutes = 15L;
        private String healthcheckMessage = "Healthcheck: still connected";
        private int inventoryFullCooldownSeconds = 300;
        private int lowDurabilityThresholdPercent = 0;
        private int lowDurabilityThresholdRemaining = 20;
        private int lowDurabilityCooldownSeconds = 60;
        private int teleportDistanceThreshold = 32;
        private int teleportCooldownSeconds = 30;
        private int chatMentionCooldownSeconds = 10;
        private int serverBroadcastCooldownSeconds = 30;
        private List<String> chatMentionKeywords = new ArrayList<>();
        private List<String> serverBroadcastKeywords = new ArrayList<>(List.of("restart in", "bảo trì", "bao tri", "maintenance", "reboot", "shutdown"));

        private ModConfigFile() {
        }

        private ModConfigFile(String webhookUrl, boolean enableStartupMessage, boolean enableJoinMessage, boolean enableDisconnectMessage, boolean enableDeathMessage, boolean enableHealthcheck, boolean enableInventoryFullAlert, boolean enableLowDurabilityAlert, boolean enableChatMentionsAlert, boolean enableUnexpectedTeleportAlert, boolean enableServerBroadcastAlert, long healthcheckMinutes, String healthcheckMessage, int inventoryFullCooldownSeconds, int lowDurabilityThresholdPercent, int lowDurabilityThresholdRemaining, int lowDurabilityCooldownSeconds, int teleportDistanceThreshold, int teleportCooldownSeconds, int chatMentionCooldownSeconds, int serverBroadcastCooldownSeconds, List<String> chatMentionKeywords, List<String> serverBroadcastKeywords) {
            this.webhookUrl = webhookUrl;
            this.enableStartupMessage = enableStartupMessage;
            this.enableJoinMessage = enableJoinMessage;
            this.enableDisconnectMessage = enableDisconnectMessage;
            this.enableDeathMessage = enableDeathMessage;
            this.enableHealthcheck = enableHealthcheck;
            this.enableInventoryFullAlert = enableInventoryFullAlert;
            this.enableLowDurabilityAlert = enableLowDurabilityAlert;
            this.enableChatMentionsAlert = enableChatMentionsAlert;
            this.enableUnexpectedTeleportAlert = enableUnexpectedTeleportAlert;
            this.enableServerBroadcastAlert = enableServerBroadcastAlert;
            this.healthcheckMinutes = healthcheckMinutes;
            this.healthcheckMessage = healthcheckMessage;
            this.inventoryFullCooldownSeconds = inventoryFullCooldownSeconds;
            this.lowDurabilityThresholdPercent = lowDurabilityThresholdPercent;
            this.lowDurabilityThresholdRemaining = lowDurabilityThresholdRemaining;
            this.lowDurabilityCooldownSeconds = lowDurabilityCooldownSeconds;
            this.teleportDistanceThreshold = teleportDistanceThreshold;
            this.teleportCooldownSeconds = teleportCooldownSeconds;
            this.chatMentionCooldownSeconds = chatMentionCooldownSeconds;
            this.serverBroadcastCooldownSeconds = serverBroadcastCooldownSeconds;
            this.chatMentionKeywords = chatMentionKeywords;
            this.serverBroadcastKeywords = serverBroadcastKeywords;
        }

        private ModConfig toConfig() {
            List<String> cleanedChatKeywords = cleanKeywords(chatMentionKeywords);
            List<String> cleanedBroadcastKeywords = cleanKeywords(serverBroadcastKeywords);
            return new ModConfig(
                webhookUrl == null ? "" : webhookUrl,
                enableStartupMessage,
                enableJoinMessage,
                enableDisconnectMessage,
                enableDeathMessage,
                enableHealthcheck,
                enableInventoryFullAlert,
                enableLowDurabilityAlert,
                enableChatMentionsAlert,
                enableUnexpectedTeleportAlert,
                enableServerBroadcastAlert,
                healthcheckMinutes,
                healthcheckMessage == null ? "" : healthcheckMessage,
                inventoryFullCooldownSeconds,
                lowDurabilityThresholdPercent,
                lowDurabilityThresholdRemaining,
                lowDurabilityCooldownSeconds,
                teleportDistanceThreshold,
                teleportCooldownSeconds,
                chatMentionCooldownSeconds,
                serverBroadcastCooldownSeconds,
                cleanedChatKeywords,
                cleanedBroadcastKeywords
            );
        }

        private static List<String> cleanKeywords(List<String> keywords) {
            if (keywords == null || keywords.isEmpty()) {
                return List.of();
            }
            List<String> cleaned = new ArrayList<>();
            for (String keyword : keywords) {
                if (keyword == null || keyword.isBlank()) {
                    continue;
                }
                cleaned.add(keyword.trim());
            }
            return List.copyOf(cleaned);
        }
    }
}
