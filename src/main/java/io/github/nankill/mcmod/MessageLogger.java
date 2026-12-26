package io.github.nankill.mcmod;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import net.fabricmc.loader.api.FabricLoader;

public final class MessageLogger {
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ISO_INSTANT;
    private static final Path LOG_FILE = FabricLoader.getInstance()
            .getGameDir()
            .resolve("logs")
            .resolve("mcmod-messages.log");
    private static final Object LOCK = new Object();
    private static volatile boolean sessionStarted = false;

    private MessageLogger() {}

    public static void startSession() {
        synchronized (LOCK) {
            try {
                Files.createDirectories(LOG_FILE.getParent());
                if (sessionStarted) {
                    return;
                }
                sessionStarted = true;
                String header = "\n===== SESSION START " + TIME_FORMAT.format(Instant.now()) + " =====\n";
                Files.writeString(LOG_FILE, header, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException ignored) {
            }
        }
    }

    public static void log(String channel, String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        if (!sessionStarted) {
            startSession();
        }
        String line = TIME_FORMAT.format(Instant.now()) + " [" + channel + "] " + text;
        synchronized (LOCK) {
            try {
                Files.writeString(LOG_FILE, line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException ignored) {
            }
        }
    }

    public static Path getLogFile() {
        return LOG_FILE;
    }
}
