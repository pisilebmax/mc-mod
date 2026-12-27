package io.github.nankill.mcmod.mixin;

import io.github.nankill.mcmod.AlertController;
import io.github.nankill.mcmod.FishingBot;
import io.github.nankill.mcmod.McModClient;
import io.github.nankill.mcmod.MessageLogger;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
public class TitleMessageMixin {

    @Inject(method = "onTitle", at = @At("TAIL"))
    private void mcmod$onTitle(TitleS2CPacket packet, CallbackInfo ci) {
        Text title = packet.text();
        if (title == null) return;
        String raw = title.getString();
        if (raw == null) return;
        MessageLogger.log("TITLE", raw);
        AlertController controller = McModClient.ALERT_CONTROLLER;
        if (controller != null) controller.onTitleMessage(title);
        FishingBot bot = McModClient.FISHING_BOT;
        if (bot != null) bot.onTitle(raw);
    }

    @Inject(method = "onSubtitle", at = @At("TAIL"))
    private void mcmod$onSubtitle(SubtitleS2CPacket packet, CallbackInfo ci) {
        Text subtitle = packet.text();
        if (subtitle == null) return;
        String raw = subtitle.getString();
        if (raw == null) return;
        MessageLogger.log("SUBTITLE", raw);
        AlertController controller = McModClient.ALERT_CONTROLLER;
        if (controller != null) controller.onSubtitleMessage(subtitle);
        FishingBot bot = McModClient.FISHING_BOT;
        if (bot != null) bot.onSubtitle(raw);
    }
}
