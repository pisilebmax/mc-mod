package io.github.nankill.mcmod;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.option.KeyMapping;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public final class McModClient implements ClientModInitializer {
    static final ModConfig CONFIG = ModConfig.load();
    static final WebhookService WEBHOOK_SERVICE = new WebhookService(CONFIG);
    static final SessionState SESSION_STATE = new SessionState();
    static final AlertController ALERT_CONTROLLER = new AlertController(CONFIG, SESSION_STATE, WEBHOOK_SERVICE);
    private static KeyMapping toggleAfkKey;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("mcmod", "main")
        );
        toggleAfkKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.mcmod.toggle_afk",
                InputConstants.Type.KEYSYM,
                InputConstants.KEY_K,
                category
        ));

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
            while (toggleAfkKey.consumeClick()) {
                ALERT_CONTROLLER.toggleAfkMode();
                if (client.player != null) {
                    String status = ALERT_CONTROLLER.isAfkModeEnabled() ? "ON" : "OFF";
                    client.player.displayClientMessage(Text.literal("AFK notifications: " + status), true);
                }
            }
        });

        ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, receptionTimestamp) ->
                ALERT_CONTROLLER.onChatMessage(message, sender));
        ClientReceiveMessageEvents.GAME.register((message, overlay) ->
                ALERT_CONTROLLER.onGameMessage(message, overlay));
    }
}
