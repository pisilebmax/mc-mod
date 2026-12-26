package io.github.nankill.mcmod.mixin;

import io.github.nankill.mcmod.McModClient;
import io.github.nankill.mcmod.WebhookPayload;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.DeathMessageS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
public class DeathMessageMixin {
    @Inject(method = "onDeathMessage", at = @At("TAIL"))
    private void mcmod_onDeathMessage(DeathMessageS2CPacket packet, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null) {
            return;
        }
        if (!McModClient.CONFIG.enableDeathMessage) {
            return;
        }
        WebhookPayload payload = WebhookPayload.death(McModClient.CONFIG, McModClient.SESSION_STATE, client, packet.message());
        McModClient.WEBHOOK_SERVICE.enqueue(payload);
    }
}
