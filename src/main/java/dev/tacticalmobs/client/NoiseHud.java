package dev.tacticalmobs.client;

import net.minecraft.client.resources.language.I18n;
import dev.tacticalmobs.TacticalMobs;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/** Шкалы в левом верхнем углу, каждая на своей подложке: угроза (тёплые цвета) и шум (холодные). */
public final class NoiseHud {
    private static final int WIDTH = 60;
    /** Радиус, при котором полоска заполнена целиком. */
    private static final float FULL = 32f;
    /** Отступ шкалы от подписи. */
    private static final int BAR_X = 44;
    /** Границы панели относительно точки (x, y): для перетаскивания. */
    static final int LEFT = 6, TOP = 3, PANEL_W = 137, PANEL_H = 14;

    private static int target;
    private static int listeners;
    private static float shown;
    private static int threat = -1;

    private NoiseHud() {}

    public static void register() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(TacticalMobs.MOD_ID, "noise_hud"),
                NoiseHud::render);
    }

    public static void update(int radius, int newListeners) {
        target = Math.max(0, radius);
        listeners = Math.max(0, newListeners);
    }

    public static void updateThreat(int points) {
        threat = points;
    }

    /** Растёт сразу, спадает плавно. */
    public static void tick() {
        shown = Math.max(target, shown - 1.5f);
    }

    public static void reset() {
        target = 0;
        listeners = 0;
        shown = 0;
        threat = -1;
    }

    /** Подложка с цветной полосой слева: по ней шкалы различаются с первого взгляда. */
    private static void panel(GuiGraphicsExtractor graphics, int extra, int accent) {
        graphics.fill(-LEFT, -TOP, BAR_X + WIDTH + 3 + extra, 11, 0x90000000);
        graphics.fill(-LEFT, -TOP, -4, 11, accent);
    }

    private static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || HudEditScreen.open) return;
        if (NightComboHudConfig.noiseEnabled && shown > 0) drawNoise(graphics, shown, listeners);
        if (NightComboHudConfig.threatEnabled && threat >= 0) drawThreat(graphics, threat);
    }

    static void drawNoise(GuiGraphicsExtractor graphics, float value, int count) {
        Font font = Minecraft.getInstance().font;
        float scale = NightComboHudConfig.noiseScale / 100f;
        graphics.pose().pushMatrix();
        graphics.pose().translate(NightComboHudConfig.noiseX, NightComboHudConfig.noiseY);
        graphics.pose().scale(scale, scale);
        int color = value < 8 ? 0xFF5FD7FF : value < 16 ? 0xFF4F8CFF : 0xFFD36BFF;
        String text = count > 0 ? "! " + count : "";
        panel(graphics, text.isEmpty() ? 0 : font.width(text) + 4, 0xFF5FD7FF);
        graphics.text(font, I18n.get("tacticalmobs.hud.noise"), 0, 0, 0xFF5FD7FF);
        graphics.fill(BAR_X, 1, BAR_X + WIDTH, 7, 0xC010121A);
        graphics.fill(BAR_X, 1, BAR_X + Math.round(WIDTH * Math.min(1f, value / FULL)), 7, color);
        if (!text.isEmpty()) graphics.text(font, text, BAR_X + WIDTH + 4, 0, 0xFFFF7777);
        graphics.pose().popMatrix();
    }

    static void drawThreat(GuiGraphicsExtractor graphics, int points) {
        Font font = Minecraft.getInstance().font;
        float scale = NightComboHudConfig.threatScale / 100f;
        graphics.pose().pushMatrix();
        graphics.pose().translate(NightComboHudConfig.threatX, NightComboHudConfig.threatY);
        graphics.pose().scale(scale, scale);
        int color = points < 6 ? 0xFFFFD27A : points < 12 ? 0xFFFF9A3C : 0xFFFF4444;
        String level = points / 3 + "/5";
        panel(graphics, font.width(level) + 4, 0xFFFF9A3C);
        graphics.text(font, I18n.get("tacticalmobs.hud.threat"), 0, 0, 0xFFFF9A3C);
        graphics.text(font, level, BAR_X + WIDTH + 4, 0, color);
        for (int i = 0; i < 5; i++) { // пять делений по три очка = уровни угрозы
            int left = BAR_X + i * 12;
            int filled = Math.max(0, Math.min(3, points - i * 3));
            graphics.fill(left, 1, left + 11, 7, 0xC010121A);
            graphics.fill(left, 1, left + filled * 11 / 3, 7, color);
        }
        graphics.pose().popMatrix();
    }
}
