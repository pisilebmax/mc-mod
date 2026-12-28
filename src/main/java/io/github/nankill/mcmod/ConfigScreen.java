package io.github.nankill.mcmod;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.ElementListWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

public class ConfigScreen extends Screen {
    private final Screen parent;
    private ElementListWidget<ConfigEntry> list;

    public ConfigScreen(Screen parent) {
        super(Text.literal("mc-mod Config"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int listTop = 30;
        int listBottom = this.height - 40;

        this.list = new ElementListWidget<>(this.client, this.width, this.height, listTop, listBottom, 24) {
            @Override
            protected int getScrollbarPositionX() {
                return this.width - 6;
            }

            @Override
            public int getRowWidth() {
                return ConfigScreen.this.width - 40;
            }
        };

        addEntries();
        this.addDrawableChild(this.list);

        this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Apply & Save"),
                        b -> applyAndClose())
                .dimensions(this.width / 2 - 155, this.height - 30, 150, 20)
                .build());

        this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Cancel"),
                        b -> close())
                .dimensions(this.width / 2 + 5, this.height - 30, 150, 20)
                .build());
    }

    private void addEntries() {
        ModConfig cfg = McModClient.CONFIG;

        addTextField("Webhook URL", cfg.webhookUrl, v -> cfg.webhookUrl = v);
        addTextField("Healthcheck Message", cfg.healthcheckMessage, v -> cfg.healthcheckMessage = v);

        addToggle("Startup Message", cfg.enableStartupMessage, v -> cfg.enableStartupMessage = v);
        addToggle("Join Message", cfg.enableJoinMessage, v -> cfg.enableJoinMessage = v);
        addToggle("Disconnect Message", cfg.enableDisconnectMessage, v -> cfg.enableDisconnectMessage = v);
        addToggle("Death Message", cfg.enableDeathMessage, v -> cfg.enableDeathMessage = v);
        addToggle("Healthcheck", cfg.enableHealthcheck, v -> cfg.enableHealthcheck = v);
        addToggle("Inventory Full Alert", cfg.enableInventoryFullAlert, v -> cfg.enableInventoryFullAlert = v);
        addToggle("Low Durability Alert", cfg.enableLowDurabilityAlert, v -> cfg.enableLowDurabilityAlert = v);
        addToggle("Chat Mentions Alert", cfg.enableChatMentionsAlert, v -> cfg.enableChatMentionsAlert = v);
        addToggle("Unexpected Teleport Alert", cfg.enableUnexpectedTeleportAlert, v -> cfg.enableUnexpectedTeleportAlert = v);
        addToggle("Server Broadcast Alert", cfg.enableServerBroadcastAlert, v -> cfg.enableServerBroadcastAlert = v);

        addNumber("Healthcheck Minutes", (int) cfg.healthcheckMinutes, v -> cfg.healthcheckMinutes = v);
        addNumber("Fishing Hotbar Slot (1-9)", cfg.fishingHotbarSwitchSlot, v -> cfg.fishingHotbarSwitchSlot = v);
        addNumber("Fishing Switch Delay (ms)", cfg.fishingSwitchDelayMs, v -> cfg.fishingSwitchDelayMs = v);
        addNumber("Fishing Reel Interval (ms)", cfg.fishingReelIntervalMs, v -> cfg.fishingReelIntervalMs = v);
        addNumber("Fishing Wait Bite Timeout (ms)", (int) cfg.fishingWaitBiteTimeoutMs, v -> cfg.fishingWaitBiteTimeoutMs = v);
        addNumber("Auto-Clicker Interval (ms)", cfg.autoClickerIntervalMs, v -> cfg.autoClickerIntervalMs = v);
        addNumber("Auto-Clicker Random %", cfg.autoClickerRandomPercent, v -> cfg.autoClickerRandomPercent = v);
    }

    private void addTextField(String label, String initial, Consumer<String> setter) {
        TextFieldWidget field = new TextFieldWidget(this.textRenderer, 0, 0, 200, 20, Text.literal(label));
        field.setText(initial != null ? initial : "");
        field.setMaxLength(2000);
        ConfigEntry entry = new ConfigEntry(label, field, () -> setter.accept(field.getText()));
        this.list.addEntry(entry);
    }

    private void addToggle(String label, boolean initial, Consumer<Boolean> setter) {
        final boolean[] current = {initial};
        ButtonWidget button = ButtonWidget.builder(
                        Text.literal(initial ? "ON" : "OFF"),
                        b -> {
                            current[0] = !current[0];
                            b.setMessage(Text.literal(current[0] ? "ON" : "OFF"));
                        })
                .dimensions(0, 0, 60, 20)
                .build();
        ConfigEntry entry = new ConfigEntry(label, button, () -> setter.accept(current[0]));
        this.list.addEntry(entry);
    }

    private void addNumber(String label, int initial, Consumer<Integer> setter) {
        TextFieldWidget field = new TextFieldWidget(this.textRenderer, 0, 0, 100, 20, Text.literal(label));
        field.setText(String.valueOf(initial));
        field.setMaxLength(10);
        ConfigEntry entry = new ConfigEntry(label, field, () -> {
            try {
                int value = Integer.parseInt(field.getText().trim());
                setter.accept(value);
            } catch (NumberFormatException ignored) {}
        });
        this.list.addEntry(entry);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.renderBackground(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, 10, 0xFFFFFF);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        if (this.client != null) {
            this.client.setScreen(this.parent);
        }
    }

    private void applyAndClose() {
        for (ConfigEntry entry : this.list.children()) {
            entry.save();
        }
        McModClient.CONFIG.validate();
        McModClient.CONFIG.save();
        this.close();
    }

    public static class ConfigEntry extends ElementListWidget.Entry<ConfigEntry> {
        private final String label;
        private final ClickableWidget widget;
        private final Runnable saveAction;

        public ConfigEntry(String label, ClickableWidget widget, Runnable saveAction) {
            this.label = label;
            this.widget = widget;
            this.saveAction = saveAction;
        }

        public void save() {
            this.saveAction.run();
        }

        @Override
        public void render(DrawContext context, int index, int y, int x, int entryWidth, int entryHeight, int mouseX, int mouseY, boolean hovered, float tickDelta) {
            MinecraftClient client = MinecraftClient.getInstance();
            context.drawText(client.textRenderer, this.label, x + 5, y + (entryHeight - 8) / 2, 0xFFFFFF, true);
            this.widget.setX(x + entryWidth - 210);
            this.widget.setY(y + (entryHeight - 20) / 2);
            this.widget.render(context, mouseX, mouseY, tickDelta);
        }

        @Override
        public List<? extends Element> children() {
            return List.of(this.widget);
        }
    }
}
