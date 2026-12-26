package io.github.nankill.mcmod;

import java.time.Instant;

public final class DiscordTimestamps {
    private DiscordTimestamps() {}

    public static String full(Instant instant) {
        if (instant == null) return "";
        return "<t:" + instant.getEpochSecond() + ":f>";
    }

    public static String relative(Instant instant) {
        if (instant == null) return "";
        return "<t:" + instant.getEpochSecond() + ":R>";
    }
}
