package io.github.nankill.mcmod.mixin;

import io.github.nankill.mcmod.McModClient;
import io.github.nankill.mcmod.MessageLogger;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
public final class TitleMessageMixin {
    @Inject(method = "onTitle", at = @At("TAIL"))
    private void mcmod_onTitle(TitleS2CPacket packet, CallbackInfo ci) {
        String text = packet.text().getString();
        MessageLogger.log("TITLE", text);
        McModClient.ALERT_CONTROLLER.onTitleMessage(packet.text());
    }

    @Inject(method = "onSubtitle", at = @At("TAIL"))
    private void mcmod_onSubtitle(SubtitleS2CPacket packet, CallbackInfo ci) {
        String text = packet.text().getString();
        MessageLogger.log("SUBTITLE", text);
        McModClient.ALERT_CONTROLLER.onTitleMessage(packet.text());
    }
}
