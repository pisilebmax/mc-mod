package io.github.nankill.mcmod;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

public class ModConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public String webhookUrl = "";
    public boolean enableStartupMessage = true;
    public boolean enableJoinMessage = true;
    public boolean enableDisconnectMessage = true;
    public boolean enableDeathMessage = true;
    public boolean enableHealthcheck = true;
    public boolean enableInventoryFullAlert = false;
    public boolean enableLowDurabilityAlert = false;
    public boolean enableChatMentionsAlert = true;
    public boolean enableUnexpectedTeleportAlert = true;
    public boolean enableServerBroadcastAlert = true;
    public long healthcheckMinutes = 15L;
    public String healthcheckMessage = "Healthcheck: still connected";
    public int inventoryFullCooldownSeconds = 300;
    public int lowDurabilityThresholdPercent = 0;
    public int lowDurabilityThresholdRemaining = 20;
    public int lowDurabilityCooldownSeconds = 60;
    public int teleportDistanceThreshold = 32;
    public int teleportCooldownSeconds = 30;
    public int chatMentionCooldownSeconds = 10;
    public int serverBroadcastCooldownSeconds = 30;
    public List<String> chatMentionKeywords = new ArrayList<>();
    public List<String> serverBroadcastKeywords = new ArrayList<>(List.of(
            "restart in", "bảo trì", "bao tri", "maintenance", "reboot", "shutdown"
    ));

    // fishing bot
    public int fishingHotbarSwitchSlot = 2;
    public int fishingSwitchDelayMs = 2000;
    public int fishingReelIntervalMs = 60;
    public long fishingWaitBiteTimeoutMs = 25000L;

    // auto-clicker
    public int autoClickerIntervalMs = 500;
    public int autoClickerRandomPercent = 20;

    public ModConfig() {
    }

    public void reload() {
        try {
            Path configPath = FabricLoader.getInstance()
                    .getConfigDir().resolve("mc-mod.json");
            if (!Files.exists(configPath)) {
                return;
            }
            String json = Files.readString(configPath);
            ModConfigFile file = GSON.fromJson(json, ModConfigFile.class);
            if (file != null) {
                applyFrom(file);
                validate();
            }
        } catch (Exception e) {
            // silent
        }
    }

    public void save() {
        try {
            Path configPath = FabricLoader.getInstance()
                    .getConfigDir().resolve("mc-mod.json");
            String json = GSON.toJson(this);
            Files.writeString(configPath, json);
        } catch (Exception e) {
            // silent
        }
    }

    public void applyFrom(ModConfigFile file) {
        if (file == null) return;
        if (file.webhookUrl != null) this.webhookUrl = file.webhookUrl;
        this.enableStartupMessage = file.enableStartupMessage;
        this.enableJoinMessage = file.enableJoinMessage;
        this.enableDisconnectMessage = file.enableDisconnectMessage;
        this.enableDeathMessage = file.enableDeathMessage;
        this.enableHealthcheck = file.enableHealthcheck;
        this.enableInventoryFullAlert = file.enableInventoryFullAlert;
        this.enableLowDurabilityAlert = file.enableLowDurabilityAlert;
        this.enableChatMentionsAlert = file.enableChatMentionsAlert;
        this.enableUnexpectedTeleportAlert = file.enableUnexpectedTeleportAlert;
        this.enableServerBroadcastAlert = file.enableServerBroadcastAlert;
        this.healthcheckMinutes = file.healthcheckMinutes;
        if (file.healthcheckMessage != null) this.healthcheckMessage = file.healthcheckMessage;
        this.inventoryFullCooldownSeconds = file.inventoryFullCooldownSeconds;
        this.lowDurabilityThresholdPercent = file.lowDurabilityThresholdPercent;
        this.lowDurabilityThresholdRemaining = file.lowDurabilityThresholdRemaining;
        this.lowDurabilityCooldownSeconds = file.lowDurabilityCooldownSeconds;
        this.teleportDistanceThreshold = file.teleportDistanceThreshold;
        this.teleportCooldownSeconds = file.teleportCooldownSeconds;
        this.chatMentionCooldownSeconds = file.chatMentionCooldownSeconds;
        this.serverBroadcastCooldownSeconds = file.serverBroadcastCooldownSeconds;
        if (file.chatMentionKeywords != null) this.chatMentionKeywords = new ArrayList<>(file.chatMentionKeywords);
        if (file.serverBroadcastKeywords != null) this.serverBroadcastKeywords = new ArrayList<>(file.serverBroadcastKeywords);
        this.fishingHotbarSwitchSlot = file.fishingHotbarSwitchSlot;
        this.fishingSwitchDelayMs = file.fishingSwitchDelayMs;
        this.fishingReelIntervalMs = file.fishingReelIntervalMs;
        this.fishingWaitBiteTimeoutMs = file.fishingWaitBiteTimeoutMs;
        this.autoClickerIntervalMs = file.autoClickerIntervalMs;
        this.autoClickerRandomPercent = file.autoClickerRandomPercent;
    }

    public void validate() {
        if (healthcheckMinutes < 1L) healthcheckMinutes = 1L;
        if (healthcheckMinutes > 720L) healthcheckMinutes = 720L;
        if (inventoryFullCooldownSeconds < 0) inventoryFullCooldownSeconds = 0;
        if (lowDurabilityCooldownSeconds < 0) lowDurabilityCooldownSeconds = 0;
        if (teleportCooldownSeconds < 0) teleportCooldownSeconds = 0;
        if (chatMentionCooldownSeconds < 0) chatMentionCooldownSeconds = 0;
        if (serverBroadcastCooldownSeconds < 0) serverBroadcastCooldownSeconds = 0;
        if (fishingHotbarSwitchSlot < 1 || fishingHotbarSwitchSlot > 9) fishingHotbarSwitchSlot = 2;
        if (fishingSwitchDelayMs < 500) fishingSwitchDelayMs = 500;
        if (fishingSwitchDelayMs > 10000) fishingSwitchDelayMs = 10000;
        if (fishingReelIntervalMs < 40) fishingReelIntervalMs = 40;
        if (fishingReelIntervalMs > 100) fishingReelIntervalMs = 100;
        if (fishingWaitBiteTimeoutMs < 10_000L) fishingWaitBiteTimeoutMs = 10_000L;
        if (fishingWaitBiteTimeoutMs > 60_000L) fishingWaitBiteTimeoutMs = 60_000L;
        if (autoClickerIntervalMs < 50) autoClickerIntervalMs = 50;
        if (autoClickerIntervalMs > 5000) autoClickerIntervalMs = 5000;
        if (autoClickerRandomPercent < 0) autoClickerRandomPercent = 0;
        if (autoClickerRandomPercent > 100) autoClickerRandomPercent = 100;
    }

    public static class ModConfigFile {
        public String webhookUrl = "";
        public boolean enableStartupMessage = true;
        public boolean enableJoinMessage = true;
        public boolean enableDisconnectMessage = true;
        public boolean enableDeathMessage = true;
        public boolean enableHealthcheck = true;
        public boolean enableInventoryFullAlert = false;
        public boolean enableLowDurabilityAlert = false;
        public boolean enableChatMentionsAlert = true;
        public boolean enableUnexpectedTeleportAlert = true;
        public boolean enableServerBroadcastAlert = true;
        public long healthcheckMinutes = 15L;
        public String healthcheckMessage = "Healthcheck: still connected";
        public int inventoryFullCooldownSeconds = 300;
        public int lowDurabilityThresholdPercent = 0;
        public int lowDurabilityThresholdRemaining = 20;
        public int lowDurabilityCooldownSeconds = 60;
        public int teleportDistanceThreshold = 32;
        public int teleportCooldownSeconds = 30;
        public int chatMentionCooldownSeconds = 10;
        public int serverBroadcastCooldownSeconds = 30;
        public List<String> chatMentionKeywords = new ArrayList<>();
        public List<String> serverBroadcastKeywords = new ArrayList<>(List.of(
                "restart in", "bảo trì", "bao tri", "maintenance", "reboot", "shutdown"
        ));
        public int fishingHotbarSwitchSlot = 2;
        public int fishingSwitchDelayMs = 2000;
        public int fishingReelIntervalMs = 60;
        public long fishingWaitBiteTimeoutMs = 25000L;
        public int autoClickerIntervalMs = 500;
        public int autoClickerRandomPercent = 20;
    }
}
