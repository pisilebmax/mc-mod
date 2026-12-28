package io.github.nankill.mcmod;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

public final class DiscordTimestamps {
    private static final ZoneId WIB = ZoneId.of("Asia/Jakarta");
    private static final DateTimeFormatter WIB_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'WIB'");

    private DiscordTimestamps() {}

    public static String full(Instant instant) {
        if (instant == null) return "";
        return "<t:" + instant.getEpochSecond() + ":f>";
    }

    public static String relative(Instant instant) {
        if (instant == null) return "";
        return "<t:" + instant.getEpochSecond() + ":R>";
    }

    public static String wib(Instant instant) {
        if (instant == null) return "";
        ZonedDateTime zdt = instant.atZone(WIB);
        return zdt.format(WIB_FORMAT);
    }
}
