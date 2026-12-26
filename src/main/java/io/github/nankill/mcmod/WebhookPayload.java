package io.github.nankill.mcmod;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.DisconnectionInfo;
import net.minecraft.text.Text;

public record WebhookPayload(String username, String content, List<Embed> embeds) {
    private static final int MAX_FIELD_VALUE_LEN = 900;
    private static final String PING_USER_ID = "990498278569295914";

    private static String buildMention(boolean critical) {
        if (!critical) return null;
        return "<@" + PING_USER_ID + ">";
    }

    public static WebhookPayload alert(String title, String description, String color, List<Field> fields) {
        return alert(title, description, color, fields, false);
    }

    public static WebhookPayload alert(String title, String description, String color, List<Field> fields, boolean critical) {
        Embed embed = new Embed(safe(title), safe(description), parseColor(color), fields == null ? List.of() : fields);
        return new WebhookPayload("mc-mod", buildMention(critical), List.of(embed));
    }

    public static Field field(String name, String value, boolean inline) {
        return new Field(safe(name), safeLimit(value), inline);
    }

    // Startup ringan: cuma player, status, server, waktu. Tanpa system snapshot.
    public static WebhookPayload startup(ModConfig config, MinecraftClient client) {
        if (!config.enableStartupMessage) return empty();
        Instant now = Instant.now();
        String server = "Not connected";
        if (client != null && client.getCurrentServerEntry() != null) {
            String address = client.getCurrentServerEntry().address;
            if (address != null && !address.isBlank()) server = address;
        }
        String status = (client != null && client.player != null) ? "Connected" : "Client ready";
        List<Field> fields = new ArrayList<>();
        fields.add(new Field("Player", safe(startupPlayer(client)), true));
        fields.add(new Field("Status", status, true));
        fields.add(new Field("Server", safe(server), true));
        fields.add(new Field("Time", DiscordTimestamps.full(now), false));
        fields.add(new Field("Relative", DiscordTimestamps.relative(now), false));
        Embed embed = new Embed("Client Started", "Minecraft client has started", parseColor("#f1c40f"), fields);
        return new WebhookPayload("mc-mod", null, List.of(embed));
    }

    public static WebhookPayload join(ModConfig config, SessionState sessionState, MinecraftClient client) {
        if (!config.enableJoinMessage) return empty();
        return build("Join", "Player joined the server", sessionState, null, client, "#2ecc71", false);
    }

    public static WebhookPayload disconnect(ModConfig config, SessionState sessionState, MinecraftClient client, ClientPlayNetworkHandler handler) {
        if (!config.enableDisconnectMessage) return empty();
        String reason = "No reason provided";
        if (handler != null && handler.getConnection() != null) {
            DisconnectionInfo info = handler.getConnection().getDisconnectionInfo();
            if (info != null && info.reason() != null) {
                reason = info.reason().getString();
            }
        }
        return build("Disconnect", "Player left the server", sessionState, reason, client, "#e74c3c", true);
    }

    public static WebhookPayload death(ModConfig config, SessionState sessionState, MinecraftClient client, Text message) {
        if (!config.enableDeathMessage) return empty();
        String deathMessage = message == null ? "unknown" : message.getString();
        return build("Death", safe(deathMessage), sessionState, null, client, "#c0392b", true);
    }

    // Healthcheck ringan: cuma status connected, server, waktu.
    public static WebhookPayload healthcheck(ModConfig config, SessionState sessionState, MinecraftClient client) {
        if (!config.enableHealthcheck) return empty();
        Instant now = Instant.now();
        List<Field> fields = new ArrayList<>();
        fields.add(new Field("Player", safe(sessionState.playerName()), true));
        fields.add(new Field("Server", safe(sessionState.serverAddress()), true));
        fields.add(new Field("Status", "Connected", true));
        fields.add(new Field("Time", DiscordTimestamps.full(now), false));
        fields.add(new Field("Relative", DiscordTimestamps.relative(now), false));
        Embed embed = new Embed("Healthcheck", safe(config.healthcheckMessage), parseColor("#3498db"), fields);
        return new WebhookPayload("mc-mod", null, List.of(embed));
    }

    private static WebhookPayload build(String title, String description, SessionState sessionState, String reason, MinecraftClient client, String color, boolean critical) {
        Instant now = Instant.now();
        List<Field> fields = new ArrayList<>();
        fields.add(new Field("Player", sessionState.playerName(), true));
        fields.add(new Field("Server", sessionState.serverAddress(), true));
        fields.add(new Field("Time", DiscordTimestamps.full(now), false));
        fields.add(new Field("Relative", DiscordTimestamps.relative(now), false));
        if (reason != null && !reason.isBlank()) {
            fields.add(new Field("Reason", reason, false));
        }
        if (client.getCurrentServerEntry() != null) {
            String address = client.getCurrentServerEntry().address;
            if (address != null && !address.isBlank()) {
                fields.add(new Field("Server IP", address, false));
            }
        }
        Embed embed = new Embed(title, description, parseColor(color), fields);
        return new WebhookPayload("mc-mod", buildMention(critical), List.of(embed));
    }

    private static Integer parseColor(String color) {
        if (color == null) return null;
        String s = color.trim();
        if (s.isEmpty()) return null;
        if (s.startsWith("#")) {
            s = s.substring(1);
        } else if (s.startsWith("0x") || s.startsWith("0X")) {
            s = s.substring(2);
        }
        try {
            return Integer.parseInt(s, 16);
        } catch (NumberFormatException e) {
            try {
                return Integer.parseInt(color);
            } catch (NumberFormatException ex) {
                return null;
            }
        }
    }

    private static String startupPlayer(MinecraftClient client) {
        if (client != null && client.player != null) {
            return client.player.getName().getString();
        }
        Object session = invokeNoArg(client, "getSession");
        if (session == null) return "unknown";
        Object username = invokeNoArg(session, "getUsername");
        return username == null ? "unknown" : username.toString();
    }

    private static Object invokeNoArg(Object target, String methodName) {
        if (target == null) return null;
        try {
            java.lang.reflect.Method method = target.getClass().getMethod(methodName);
            return method.invoke(target);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String safe(String value) {
        if (value == null || value.isBlank()) return "unknown";
        return value;
    }

    private static String safeLimit(String value) {
        String safe = safe(value);
        if (safe.length() <= MAX_FIELD_VALUE_LEN) return safe;
        return safe.substring(0, MAX_FIELD_VALUE_LEN - 3) + "...";
    }

    private static WebhookPayload empty() {
        return new WebhookPayload("", null, List.of());
    }

    public boolean isEmpty() {
        return embeds == null || embeds.isEmpty();
    }

    public record Embed(String title, String description, Integer color, List<Field> fields) {}
    public record Field(String name, String value, boolean inline) {}
}
