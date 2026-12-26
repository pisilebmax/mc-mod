package io.github.nankill.mcmod;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public final class McModClient implements ClientModInitializer {
    public static final ModConfig CONFIG = ModConfig.load();
    public static final WebhookService WEBHOOK_SERVICE = new WebhookService(CONFIG);
    public static final SessionState SESSION_STATE = new SessionState();
    public static final AlertController ALERT_CONTROLLER = new AlertController(CONFIG, SESSION_STATE, WEBHOOK_SERVICE);
    private static KeyBinding toggleAfkKey;
    private static KeyBinding reloadConfigKey;

    @Override
    public void onInitializeClient() {
        MessageLogger.startSession();

        KeyBinding.Category category = KeyBinding.Category.create(
                Identifier.of("mcmod", "main")
        );
        toggleAfkKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.mcmod.toggle_afk",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_K,
                category
        ));
        reloadConfigKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.mcmod.reload_config",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_UNKNOWN,
                category
        ));

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommandManager.literal("mcmod")
                    .then(ClientCommandManager.literal("reload")
                            .executes(context -> {
                                boolean ok = CONFIG.reload();
                                context.getSource().sendFeedback(Text.literal(
                                        ok ? "mc-mod config reloaded" : "mc-mod config reload failed (see log)"
                                ));
                                return ok ? 1 : 0;
                            })));
        });

        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            WebhookPayload payload = WebhookPayload.startup(CONFIG, client);
            WEBHOOK_SERVICE.enqueue(payload);
        });

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            SESSION_STATE.onJoin(client);
            ALERT_CONTROLLER.onJoin(client);
            WebhookPayload payload = WebhookPayload.join(CONFIG, SESSION_STATE, client);
            WEBHOOK_SERVICE.enqueue(payload);
            HealthcheckScheduler.startIfNeeded(CONFIG, SESSION_STATE, client, WEBHOOK_SERVICE);
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            HealthcheckScheduler.stop();
            SESSION_STATE.onDisconnect();
            ALERT_CONTROLLER.onDisconnect();
            WebhookPayload payload = WebhookPayload.disconnect(CONFIG, SESSION_STATE, client, handler);
            WEBHOOK_SERVICE.enqueue(payload);
        });

        ClientTickEvents.END_CLIENT_TICK.register(ALERT_CONTROLLER::onClientTick);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleAfkKey.wasPressed()) {
                ALERT_CONTROLLER.toggleAfkMode();
                if (client.player != null) {
                    String status = ALERT_CONTROLLER.isAfkModeEnabled() ? "ON" : "OFF";
                    client.player.sendMessage(Text.literal("AFK notifications: " + status), true);
                }
            }
            while (reloadConfigKey.wasPressed()) {
                boolean ok = CONFIG.reload();
                if (client.player != null) {
                    client.player.sendMessage(Text.literal(
                            ok ? "mc-mod config reloaded" : "mc-mod config reload failed (see log)"
                    ), true);
                }
            }
        });

        ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, receptionTimestamp) -> {
            MessageLogger.log("CHAT", message.getString());
            ALERT_CONTROLLER.onChatMessage(message, sender);
        });
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            MessageLogger.log(overlay ? "ACTIONBAR" : "GAME", message.getString());
            ALERT_CONTROLLER.onGameMessage(message, overlay);
        });
    }
}
