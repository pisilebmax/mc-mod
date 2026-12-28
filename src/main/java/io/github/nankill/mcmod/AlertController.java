package io.github.nankill.mcmod;

import com.mojang.authlib.GameProfile;
import java.text.Normalizer;
import java.text.Normalizer.Form;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKey;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public final class AlertController {
    private static final double NEARBY_PLAYER_RADIUS = 32.0d;
    private static final double NEARBY_CLOSE_RADIUS = 8.0d;
    private static final int LOW_HUNGER_THRESHOLD = 5;
    private static final long NEARBY_AGGREGATION_COOLDOWN_MS = 30_000L;
    private static final long TITLE_SUBTITLE_WINDOW_MS = 500L;
    private static final long PENDING_TITLE_TIMEOUT_MS = 300L;

    private static final List<String> NEARBY_IGNORED_NAMES = List.of(
            "alippullpower", "reinny", "freecamera"
    );

    private static final List<String> RARE_LOOT_KEYWORDS = List.of("legendary", "divine", "secret");
    private static final List<String> TITLE_KEYWORDS = List.of(
            "level up", "levelup", "skill level", "skill up", "mentioned"
    );
    private static final Pattern WHISPER_PATTERN = Pattern.compile(">\\s*me\\s*[:\\s,]", Pattern.CASE_INSENSITIVE);

    private final ModConfig config;
    private final SessionState sessionState;
    private final WebhookService webhookService;
    private final AlertState state = new AlertState();
    private final Set<UUID> nearbyPlayersNotified = new HashSet<>();
    private final List<String> pendingNearbyPlayers = new ArrayList<>();
    private long lastNearbyFlushAt = 0L;
    private volatile boolean afkModeEnabled = true;
    private String lastSubtitle = null;
    private long lastSubtitleTime = 0L;
    private String pendingTitle = null;
    private long pendingTitleTime = 0L;

    public AlertController(ModConfig config, SessionState sessionState, WebhookService webhookService) {
        this.config = config;
        this.sessionState = sessionState;
        this.webhookService = webhookService;
    }

    public boolean isAfkModeEnabled() {
        return afkModeEnabled;
    }

    public void toggleAfkMode() {
        afkModeEnabled = !afkModeEnabled;
        if (!afkModeEnabled) {
            pendingTitle = null;
        }
    }

    public void onJoin(MinecraftClient client) {
        state.reset(client);
        nearbyPlayersNotified.clear();
        pendingNearbyPlayers.clear();
        lastSubtitle = null;
        lastSubtitleTime = 0L;
        pendingTitle = null;
        pendingTitleTime = 0L;
    }

    public void onDisconnect() {
        state.reset(null);
        nearbyPlayersNotified.clear();
        pendingNearbyPlayers.clear();
        lastSubtitle = null;
        lastSubtitleTime = 0L;
        pendingTitle = null;
        pendingTitleTime = 0L;
    }

    public void onClientTick(MinecraftClient client) {
        if (!afkModeEnabled || client == null || client.player == null || client.world == null) {
            return;
        }
        if (pendingTitle != null && System.currentTimeMillis() - pendingTitleTime > PENDING_TITLE_TIMEOUT_MS) {
            String title = pendingTitle;
            pendingTitle = null;
            String useSub = (lastSubtitle != null
                    && System.currentTimeMillis() - lastSubtitleTime < TITLE_SUBTITLE_WINDOW_MS)
                    ? lastSubtitle : null;
            fireTitleAlert(title, useSub);
        }
        checkInventoryFull(client);
        checkLowDurability(client);
        checkUnexpectedTeleport(client);
        checkLowHunger(client);
        checkNearbyPlayers(client);
    }

    public void onChatMessage(Text message, GameProfile sender) {
        if (!afkModeEnabled || !config.enableChatMentionsAlert || message == null) {
            return;
        }
        String rawMessage = message.getString();
        if (rawMessage == null || rawMessage.isBlank()) {
            return;
        }
        String senderName = sender == null ? "" : sender.name();
        boolean isFromPlayer = sender != null;
        boolean isPlayerChatFormat = rawMessage.contains("『") && rawMessage.contains("』");
        if (!senderName.isBlank()
                && normalize(senderName).equals(normalize(sessionState.playerName()))) {
            return;
        }
        if (containsAnyKeyword(rawMessage, RARE_LOOT_KEYWORDS)
                && !isFromPlayer
                && !isPlayerChatFormat) {
            if (!state.canSend(AlertType.CHAT_MENTION, config.chatMentionCooldownSeconds)) {
                return;
            }
            webhookService.enqueue(buildAlert(
                    "Rare Loot Announcement",
                    "A rare loot keyword appeared in chat",
                    "#f1c40f",
                    List.of(
                            WebhookPayload.field("Player", sessionState.playerName(), true),
                            WebhookPayload.field("Server", sessionState.serverAddress(), true),
                            WebhookPayload.field("Sender", senderName.isBlank() ? "unknown" : senderName, true),
                            WebhookPayload.field("Message", rawMessage, false)
                    )
            ));
            return;
        }
        if (isFromPlayer) {
            return;
        }
        if (!isMentionMessage(rawMessage)) {
            return;
        }
        if (!state.canSend(AlertType.CHAT_MENTION, config.chatMentionCooldownSeconds)) {
            return;
        }
        webhookService.enqueue(buildAlert(
                "Chat Mention",
                "You were mentioned or whispered to",
                "#8e44ad",
                List.of(
                        WebhookPayload.field("Player", sessionState.playerName(), true),
                        WebhookPayload.field("Server", sessionState.serverAddress(), true),
                        WebhookPayload.field("Sender", senderName.isBlank() ? "unknown" : senderName, true),
                        WebhookPayload.field("Message", rawMessage, false)
                )
        ));
    }

    public void onGameMessage(Text message, boolean overlay) {
        if (!afkModeEnabled || !config.enableServerBroadcastAlert || message == null) {
            return;
        }
        String rawMessage = message.getString();
        if (rawMessage == null || rawMessage.isBlank()) {
            return;
        }
        boolean keywordMatch = containsAnyKeyword(rawMessage, config.serverBroadcastKeywords)
                || normalize(rawMessage).contains("restart");
        if (!keywordMatch) {
            return;
        }
        if (!state.canSend(AlertType.SERVER_BROADCAST, config.serverBroadcastCooldownSeconds)) {
            return;
        }
        webhookService.enqueue(buildCriticalAlert(
                "Server Broadcast",
                overlay ? "Server sent an action-bar alert" : "Server sent an important message",
                "#d35400",
                List.of(
                        WebhookPayload.field("Player", sessionState.playerName(), true),
                        WebhookPayload.field("Server", sessionState.serverAddress(), true),
                        WebhookPayload.field("Overlay", String.valueOf(overlay), true),
                        WebhookPayload.field("Message", rawMessage, false)
                )
        ));
    }

    public void onSubtitleMessage(Text subtitle) {
        if (subtitle == null) return;
        String raw = subtitle.getString();
        if (raw == null || raw.isBlank()) return;
        lastSubtitle = raw;
        lastSubtitleTime = System.currentTimeMillis();
    }

    public void onTitleMessage(Text title) {
        if (!afkModeEnabled || !config.enableChatMentionsAlert || title == null) {
            return;
        }
        String rawTitle = title.getString();
        if (rawTitle == null || rawTitle.isBlank()) {
            return;
        }
        if (!containsAnyKeyword(rawTitle, TITLE_KEYWORDS)) {
            return;
        }
        if (!state.canSend(AlertType.TITLE_NOTIFICATION, config.chatMentionCooldownSeconds)) {
            return;
        }
        if (lastSubtitle != null
                && System.currentTimeMillis() - lastSubtitleTime < TITLE_SUBTITLE_WINDOW_MS) {
            fireTitleAlert(rawTitle, lastSubtitle);
            return;
        }
        pendingTitle = rawTitle;
        pendingTitleTime = System.currentTimeMillis();
    }

    private void fireTitleAlert(String rawTitle, String subtitle) {
        List<WebhookPayload.Field> fields = new ArrayList<>();
        fields.add(WebhookPayload.field("Player", sessionState.playerName(), true));
        fields.add(WebhookPayload.field("Server", sessionState.serverAddress(), true));
        fields.add(WebhookPayload.field("Title", rawTitle, false));
        if (subtitle != null && !subtitle.isBlank()) {
            fields.add(WebhookPayload.field("Subtitle", subtitle, false));
        }
        webhookService.enqueue(buildAlert(
                "Title Notification",
                "Server title matched a level/skill/mention keyword",
                "#9b59b6",
                fields
        ));
    }

    private void checkLowHunger(MinecraftClient client) {
        int foodLevel = client.player.getHungerManager().getFoodLevel();
        if (foodLevel > LOW_HUNGER_THRESHOLD) {
            state.setLowHungerArmed(true);
            return;
        }
        if (!state.isLowHungerArmed()) {
            return;
        }
        state.setLowHungerArmed(false);
        webhookService.enqueue(buildAlert(
                "Low Hunger",
                "Your hunger is at or below 1/4",
                "#e67e22",
                List.of(
                        WebhookPayload.field("Player", sessionState.playerName(), true),
                        WebhookPayload.field("Server", sessionState.serverAddress(), true),
                        WebhookPayload.field("Food Level", foodLevel + " / 20", true)
                )
        ));
    }

    private void checkNearbyPlayers(MinecraftClient client) {
        Set<UUID> currentlyNearby = new HashSet<>();
        for (AbstractClientPlayerEntity other : client.world.getPlayers()) {
            if (other == client.player) continue;
            double distance = Math.sqrt(client.player.squaredDistanceTo(other));
            if (distance > NEARBY_PLAYER_RADIUS) continue;
            String otherName = other.getName().getString();
            if (isIgnoredNearbyName(otherName)) continue;
            if (normalize(otherName).equals(normalize(sessionState.playerName()))) continue;

            // WHITELIST: hanya detect player yang ada di tab list (real player, bukan NPC)
            if (!isInPlayerList(client, other.getUuid())) continue;

            UUID uuid = other.getUuid();
            currentlyNearby.add(uuid);
            if (nearbyPlayersNotified.contains(uuid)) continue;
            nearbyPlayersNotified.add(uuid);
            boolean close = distance <= NEARBY_CLOSE_RADIUS;
            String prefix = close ? "🔴 " : "";
            pendingNearbyPlayers.add(prefix + otherName
                    + " (" + String.format(Locale.ROOT, "%.1f", distance) + "b)");
        }
        nearbyPlayersNotified.retainAll(currentlyNearby);

        long now = System.currentTimeMillis();
        if (!pendingNearbyPlayers.isEmpty()
                && now - lastNearbyFlushAt >= NEARBY_AGGREGATION_COOLDOWN_MS) {
            lastNearbyFlushAt = now;
            List<String> toSend = new ArrayList<>(pendingNearbyPlayers);
            pendingNearbyPlayers.clear();
            String names = String.join(", ", toSend);
            webhookService.enqueue(buildAlert(
                    "Player Nearby",
                    toSend.size() + " player(s) entered your radius",
                    "#3498db",
                    List.of(
                            WebhookPayload.field("Player", sessionState.playerName(), true),
                            WebhookPayload.field("Server", sessionState.serverAddress(), true),
                            WebhookPayload.field("Players", names, false),
                            WebhookPayload.field("Time", DiscordTimestamps.wib(Instant.now()), true)
                    )
            ));
        }
    }

    private boolean isInPlayerList(MinecraftClient client, UUID uuid) {
        if (client.getNetworkHandler() == null) return false;
        java.util.Collection<PlayerListEntry> entries = client.getNetworkHandler().getPlayerList();
        if (entries == null) return false;
        for (PlayerListEntry entry : entries) {
            GameProfile profile = entry.getProfile();
            if (profile != null && uuid.equals(profile.id())) {
                return true;
            }
        }
        return false;
    }

    private boolean isIgnoredNearbyName(String name) {
        String normalized = normalize(name);
        for (String ignored : NEARBY_IGNORED_NAMES) {
            if (normalized.equals(normalize(ignored))) {
                return true;
            }
        }
        return false;
    }

    private void checkInventoryFull(MinecraftClient client) {
        if (!config.enableInventoryFullAlert) return;
        if (!isInventoryFull(client.player.getInventory())) {
            state.setInventoryFull(false);
            return;
        }
        if (state.isInventoryFull()) return;
        if (!state.canSend(AlertType.INVENTORY_FULL, config.inventoryFullCooldownSeconds)) return;
        state.setInventoryFull(true);
        webhookService.enqueue(buildAlert(
                "Inventory Full",
                "Your inventory has no free slots left",
                "#f39c12",
                List.of(
                        WebhookPayload.field("Player", sessionState.playerName(), true),
                        WebhookPayload.field("Server", sessionState.serverAddress(), true),
                        WebhookPayload.field("Status", "All slots are occupied", false)
                )
        ));
    }

    private void checkLowDurability(MinecraftClient client) {
        if (!config.enableLowDurabilityAlert) return;
        ItemStack stack = client.player.getMainHandStack();
        if (stack.isEmpty() || !stack.isDamageable()) {
            state.setLowDurabilityArmed(false);
            return;
        }
        int maxDamage = stack.getMaxDamage();
        if (maxDamage <= 0) {
            state.setLowDurabilityArmed(false);
            return;
        }
        int remaining = maxDamage - stack.getDamage();
        int threshold = lowDurabilityThreshold(stack);
        if (remaining > threshold) {
            state.setLowDurabilityArmed(true);
            return;
        }
        if (!state.isLowDurabilityArmed()) return;
        if (!state.canSend(AlertType.LOW_DURABILITY, config.lowDurabilityCooldownSeconds)) return;
        state.setLowDurabilityArmed(false);
        webhookService.enqueue(buildAlert(
                "⚠️ Low Durability",
                "Your main-hand tool is close to breaking",
                "#c0392b",
                List.of(
                        WebhookPayload.field("Player", sessionState.playerName(), true),
                        WebhookPayload.field("Server", sessionState.serverAddress(), true),
                        WebhookPayload.field("Item", stack.getName().getString(), true),
                        WebhookPayload.field("Durability", remaining + " / " + maxDamage, true),
                        WebhookPayload.field("Threshold", threshold + " remaining", true)
                )
        ));
    }

    private void checkUnexpectedTeleport(MinecraftClient client) {
        if (!config.enableUnexpectedTeleportAlert) return;
        RegistryKey<World> currentWorld = client.world.getRegistryKey();
        Vec3d currentPos = playerPosition(client);
        if (!state.hasSnapshot()) {
            state.updateSnapshot(currentWorld, currentPos);
            return;
        }
        if (!state.canSend(AlertType.TELEPORT, config.teleportCooldownSeconds)) {
            state.updateSnapshot(currentWorld, currentPos);
            return;
        }
        if (state.hasWorldChanged(currentWorld)) {
            state.updateSnapshot(currentWorld, currentPos);
            webhookService.enqueue(buildCriticalAlert(
                    "Dimension Change",
                    "You were moved to another dimension",
                    "#16a085",
                    List.of(
                            WebhookPayload.field("Player", sessionState.playerName(), true),
                            WebhookPayload.field("Server", sessionState.serverAddress(), true),
                            WebhookPayload.field("Dimension", currentWorld.getValue().toString(), false),
                            WebhookPayload.field("Position", formatPosition(currentPos), false)
                    )
            ));
            return;
        }
        double distance = state.distanceFromSnapshot(currentPos);
        if (distance < config.teleportDistanceThreshold) {
            state.updateSnapshot(currentWorld, currentPos);
            return;
        }
        state.updateSnapshot(currentWorld, currentPos);
        webhookService.enqueue(buildCriticalAlert(
                "Unexpected Teleport",
                "You moved far away from your last AFK position",
                "#2980b9",
                List.of(
                        WebhookPayload.field("Player", sessionState.playerName(), true),
                        WebhookPayload.field("Server", sessionState.serverAddress(), true),
                        WebhookPayload.field("Distance", String.format(Locale.ROOT, "%.1f blocks", distance), true),
                        WebhookPayload.field("Position", formatPosition(currentPos), false)
                )
        ));
    }

    private boolean isInventoryFull(PlayerInventory inventory) {
        int size = inventory.size();
        for (int index = 0; index < size; index++) {
            if (inventory.getStack(index).isEmpty()) return false;
        }
        return true;
    }

    private int lowDurabilityThreshold(ItemStack stack) {
        if (config.lowDurabilityThresholdPercent > 0) {
            int maxDamage = stack.getMaxDamage();
            return Math.max(1, (int) Math.ceil(maxDamage * (config.lowDurabilityThresholdPercent / 100.0d)));
        }
        return config.lowDurabilityThresholdRemaining;
    }

    private boolean isMentionMessage(String message) {
        String normalizedMessage = normalize(message);
        String playerName = normalize(sessionState.playerName());
        if (!playerName.isBlank() && containsWord(normalizedMessage, playerName)) {
            return true;
        }
        for (String keyword : config.chatMentionKeywords) {
            if (keyword != null && !keyword.isBlank() && containsWord(normalizedMessage, normalize(keyword))) {
                return true;
            }
        }
        if (isWhisperMessage(message)) {
            return true;
        }
        return false;
    }

    private boolean isWhisperMessage(String message) {
        if (message == null) return false;
        return WHISPER_PATTERN.matcher(message).find();
    }

    private boolean containsAnyKeyword(String message, List<String> keywords) {
        String normalizedMessage = normalize(message);
        for (String keyword : keywords) {
            if (keyword == null || keyword.isBlank()) continue;
            if (normalizedMessage.contains(normalize(keyword))) return true;
        }
        return false;
    }

    private boolean containsWord(String message, String keyword) {
        if (message.isBlank() || keyword.isBlank()) return false;
        return message.contains(keyword);
    }

    private WebhookPayload buildAlert(String title, String description, String color, List fields) {
        return WebhookPayload.alert(title, description, color, fields, false);
    }

    private WebhookPayload buildCriticalAlert(String title, String description, String color, List fields) {
        return WebhookPayload.alert(title, description, color, fields, true);
    }

    private String formatPosition(Vec3d position) {
        return String.format(Locale.ROOT, "%.1f, %.1f, %.1f", position.x, position.y, position.z);
    }

    private static Vec3d playerPosition(MinecraftClient client) {
        return new Vec3d(client.player.getX(), client.player.getY(), client.player.getZ());
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) return "";
        String normalized = Normalizer.normalize(value, Form.NFKD);
        normalized = normalized.replaceAll("\\p{M}+", "");
        normalized = normalized.toLowerCase(Locale.ROOT);
        return normalized.trim();
    }

    private enum AlertType {
        INVENTORY_FULL,
        LOW_DURABILITY,
        CHAT_MENTION,
        TITLE_NOTIFICATION,
        TELEPORT,
        SERVER_BROADCAST
    }

    private static final class AlertState {
        private boolean inventoryFull;
        private boolean lowDurabilityArmed;
        private boolean lowHungerArmed = true;
        private RegistryKey<World> lastWorld;
        private Vec3d lastPosition;
        private long inventoryFullAt;
        private long lowDurabilityAt;
        private long chatMentionAt;
        private long titleNotificationAt;
        private long teleportAt;
        private long serverBroadcastAt;

        void reset(MinecraftClient client) {
            inventoryFull = false;
            lowDurabilityArmed = false;
            lowHungerArmed = true;
            if (client != null && client.world != null && client.player != null) {
                lastWorld = client.world.getRegistryKey();
                lastPosition = playerPosition(client);
            } else {
                lastWorld = null;
                lastPosition = null;
            }
        }

        boolean canSend(AlertType type, int cooldownSeconds) {
            long now = System.currentTimeMillis();
            long cooldownMillis = Math.max(0, cooldownSeconds) * 1000L;
            return switch (type) {
                case INVENTORY_FULL -> allow(now, cooldownMillis, inventoryFullAt, value -> inventoryFullAt = value);
                case LOW_DURABILITY -> allow(now, cooldownMillis, lowDurabilityAt, value -> lowDurabilityAt = value);
                case CHAT_MENTION -> allow(now, cooldownMillis, chatMentionAt, value -> chatMentionAt = value);
                case TITLE_NOTIFICATION -> allow(now, cooldownMillis, titleNotificationAt, value -> titleNotificationAt = value);
                case TELEPORT -> allow(now, cooldownMillis, teleportAt, value -> teleportAt = value);
                case SERVER_BROADCAST -> allow(now, cooldownMillis, serverBroadcastAt, value -> serverBroadcastAt = value);
            };
        }

        boolean isInventoryFull() { return inventoryFull; }
        void setInventoryFull(boolean inventoryFull) { this.inventoryFull = inventoryFull; }
        boolean isLowDurabilityArmed() { return lowDurabilityArmed; }
        void setLowDurabilityArmed(boolean lowDurabilityArmed) { this.lowDurabilityArmed = lowDurabilityArmed; }
        boolean isLowHungerArmed() { return lowHungerArmed; }
        void setLowHungerArmed(boolean lowHungerArmed) { this.lowHungerArmed = lowHungerArmed; }
        boolean hasSnapshot() { return lastWorld != null && lastPosition != null; }
        void updateSnapshot(RegistryKey<World> world, Vec3d position) {
            lastWorld = world;
            lastPosition = position;
        }
        boolean hasWorldChanged(RegistryKey<World> currentWorld) {
            return lastWorld != null && currentWorld != null && !lastWorld.equals(currentWorld);
        }
        double distanceFromSnapshot(Vec3d position) {
            if (lastPosition == null || position == null) return 0.0d;
            return lastPosition.distanceTo(position);
        }

        private interface StampSetter {
            void set(long stamp);
        }

        private boolean allow(long now, long cooldownMillis, long lastStamp, StampSetter setter) {
            if (now - lastStamp < cooldownMillis) return false;
            setter.set(now);
            return true;
        }
    }
}
