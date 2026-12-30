package dev.tacticalmobs.client;

import net.minecraft.client.resources.language.I18n;
import dev.tacticalmobs.TacticalMobs;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/** Клиентский HUD ночной серии убийств. */
public final class NightComboHud {
    private static boolean active;
    private static int points;
    private static int remainingTicks;
    private static int timeoutTicks = 20 * 30;
    private static int nightType;
    private static boolean receivedServerState;

    private NightComboHud() {}

    public static void register() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(TacticalMobs.MOD_ID, "night_combo_hud"),
                NightComboHud::render);
    }

    public static void update(boolean isActive, int newPoints, int remaining, int timeout, int type) {
        receivedServerState = true;
        active = isActive;
        points = Math.max(0, newPoints);
        remainingTicks = Math.max(0, remaining);
        timeoutTicks = Math.max(1, timeout);
        nightType = type;
    }

    public static void tick() {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null && client.level != null) {
            boolean overworld = client.level.dimension() == net.minecraft.world.level.Level.OVERWORLD;
            long time = Math.floorMod(client.level.getDefaultClockTime(), 24000L);
            boolean localNight = overworld && time >= 13000L && time < 23000L;
            // Резервное отображение: если сервер не прислал custom payload, панель всё равно видна ночью.
            if (localNight && !active) {
                active = true;
                remainingTicks = timeoutTicks;
                points = 0;
            } else if (!localNight && !receivedServerState) {
                active = false;
                points = 0;
                remainingTicks = 0;
            }
            if (localNight && TacticalMobsClient.nightmare && nightType == 0) nightType = 2;
        }
        if (active && remainingTicks > 0) {
            remainingTicks--;
            if (remainingTicks <= 0) {
                remainingTicks = 0;
                active = false;
                points = 0;
            }
        }
    }

    public static void reset() {
        active = false;
        points = 0;
        remainingTicks = 0;
        nightType = 0;
        receivedServerState = false;
    }

    private static void render(net.minecraft.client.gui.GuiGraphicsExtractor graphics,
                               net.minecraft.client.DeltaTracker deltaTracker) {
        Minecraft client = Minecraft.getInstance();
        if (!active || client.player == null || client.level == null || HudEditScreen.open) return;

        if (!NightComboHudConfig.enabled) return;
        draw(graphics);
    }

    /** Левый край панели на экране: позиция задаётся отступом от правого края. */
    static int left(int guiWidth) {
        return guiWidth - Math.round(NightComboHudConfig.width * NightComboHudConfig.comboScale / 100f)
                - NightComboHudConfig.rightOffset;
    }

    static void draw(net.minecraft.client.gui.GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        float scale = NightComboHudConfig.comboScale / 100f;
        int width = NightComboHudConfig.width;
        int height = NightComboHudConfig.height;
        graphics.pose().pushMatrix();
        graphics.pose().translate(left(graphics.guiWidth()), NightComboHudConfig.topOffset);
        graphics.pose().scale(scale, scale);
        int x = 0;
        int y = 0;
        int seconds = (remainingTicks + 19) / 20;
        int minutes = seconds / 60;
        int secs = seconds % 60;
        String timer = String.format(java.util.Locale.ROOT, "%d:%02d", minutes, secs);
        String night = switch (nightType) {
            case 2 -> I18n.get("tacticalmobs.combo.nightmare");
            case 1 -> I18n.get("tacticalmobs.combo.blood");
            default -> I18n.get("tacticalmobs.combo.normal");
        };

        graphics.fill(x, y, x + width, y + height, 0xC010121A);
        graphics.fill(x, y, x + width, y + 2, nightType == 2 ? 0xFFFF3B3B : nightType == 1 ? 0xFFE04444 : 0xFFFFB347);
        int line1 = Math.max(5, (height - 30) / 3);
        int line2 = line1 + 12;
        int line3 = line2 + 13;
        graphics.text(client.font, I18n.get("tacticalmobs.combo.title"), x + 8, y + line1, 0xFFFFFFFF);
        graphics.text(client.font, night, x + 8, y + line2,
                nightType == 2 ? 0xFFFF7777 : nightType == 1 ? 0xFFFF7777 : 0xFFFFD27A);
        graphics.text(client.font, I18n.get("tacticalmobs.combo.points", points), x + 8, y + line3, 0xFFFFFFFF);
        graphics.text(client.font, timer, x + width - 42, y + line3,
                seconds <= 5 ? 0xFFFF5555 : 0xFF8CFF9A);

        int barX = x + 8;
        int barY = y + height - 5;
        int barWidth = width - 16;
        graphics.fill(barX, barY, barX + barWidth, barY + 2, 0xFF454545);
        int filled = Math.max(0, Math.min(barWidth, Math.round(barWidth * (remainingTicks / (float) timeoutTicks))));
        if (filled > 0) {
            int color = remainingTicks <= 5 * 20 ? 0xFFFF5555 : 0xFF63D982;
            graphics.fill(barX, barY, barX + filled, barY + 2, color);
        }
        graphics.pose().popMatrix();
    }
}
