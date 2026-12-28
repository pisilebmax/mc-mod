package io.github.nankill.mcmod;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class McModClient implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("mc-mod");
    public static final ModConfig CONFIG = new ModConfig();
    public static final WebhookService WEBHOOK_SERVICE = new WebhookService(CONFIG);
    public static final SessionState SESSION_STATE = new SessionState();
    public static final AlertController ALERT_CONTROLLER = new AlertController(CONFIG, SESSION_STATE, WEBHOOK_SERVICE);
    public static final FishingBot FISHING_BOT = new FishingBot();
    public static final AutoClicker AUTOCLICKER = new AutoClicker();

    public static KeyBinding AFK_KEY;
    public static KeyBinding RELOAD_KEY;
    public static KeyBinding FISHING_KEY;
    public static KeyBinding AUTO_CLICKER_KEY;

    private static long nextHealthcheckTime = 0L;

    @Override
    public void onInitializeClient() {
        CONFIG.reload();
        MessageLogger.startSession();
        HudOverlay.register();

        KeyBinding.Category mcmodCategory = KeyBinding.Category.create(Identifier.of("mcmod", "main"));

        AFK_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.mcmod.toggle_afk",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_K,
                mcmodCategory
        ));

        RELOAD_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.mcmod.reload_config",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_UNKNOWN,
                mcmodCategory
        ));

        FISHING_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.mcmod.toggle_fishing",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_UNKNOWN,
                mcmodCategory
        ));

        AUTO_CLICKER_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.mcmod.toggle_autoclicker",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_UNKNOWN,
                mcmodCategory
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (AFK_KEY.wasPressed()) {
                ALERT_CONTROLLER.toggleAfkMode();
            }
            while (RELOAD_KEY.wasPressed()) {
                CONFIG.reload();
                if (client.player != null) {
                    client.player.sendMessage(Text.literal("§a[mc-mod] Config reloaded"), false);
                }
            }
            while (FISHING_KEY.wasPressed()) {
                FISHING_BOT.toggle(client);
            }
            while (AUTO_CLICKER_KEY.wasPressed()) {
                AUTOCLICKER.toggle(client);
            }
            ALERT_CONTROLLER.onClientTick(client);
            FISHING_BOT.onClientTick(client);
            AUTOCLICKER.onClientTick(client);

            if (CONFIG.enableHealthcheck && nextHealthcheckTime > 0L) {
                long now = System.currentTimeMillis();
                if (now >= nextHealthcheckTime) {
                    WebhookPayload payload = WebhookPayload.healthcheck(CONFIG, SESSION_STATE, client);
                    if (!payload.isEmpty()) {
                        WEBHOOK_SERVICE.enqueue(payload);
                    }
                    nextHealthcheckTime = now + (CONFIG.healthcheckMinutes * 60_000L);
                }
            }
        });

        ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, receptionTimestamp) -> {
            if (message == null) return;
            MessageLogger.log("CHAT", message.getString());
            ALERT_CONTROLLER.onChatMessage(message, sender);
        });

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (message == null) return;
            String raw = message.getString();
            MessageLogger.log(overlay ? "ACTIONBAR" : "GAME", raw);
            ALERT_CONTROLLER.onGameMessage(message, overlay);
            FISHING_BOT.onGameMessage(raw);
        });

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            SESSION_STATE.onJoin(client);
            ALERT_CONTROLLER.onJoin(client);
            WebhookPayload payload = WebhookPayload.join(CONFIG, SESSION_STATE, client);
            if (!payload.isEmpty()) {
                WEBHOOK_SERVICE.enqueue(payload);
            }
            nextHealthcheckTime = System.currentTimeMillis() + (CONFIG.healthcheckMinutes * 60_000L);
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            WebhookPayload payload = WebhookPayload.disconnect(CONFIG, SESSION_STATE, client, handler);
            if (!payload.isEmpty()) {
                WEBHOOK_SERVICE.enqueue(payload);
            }
            SESSION_STATE.onDisconnect();
            ALERT_CONTROLLER.onDisconnect();
            FISHING_BOT.onDisconnect();
            AUTOCLICKER.onDisconnect();
            nextHealthcheckTime = 0L;
        });

        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            WebhookPayload payload = WebhookPayload.startup(CONFIG, client);
            if (!payload.isEmpty()) {
                WEBHOOK_SERVICE.enqueue(payload);
            }
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommandManager.literal("mcmod")
                    .then(ClientCommandManager.literal("reload").executes(context -> {
                        CONFIG.reload();
                        context.getSource().sendFeedback(Text.literal("§a[mc-mod] Config reloaded"));
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("config").executes(context -> {
                        MinecraftClient client = MinecraftClient.getInstance();
                        client.send(() -> client.setScreen(new ConfigScreen(client.currentScreen)));
                        return 1;
                    }))
            );
        });
    }
}
