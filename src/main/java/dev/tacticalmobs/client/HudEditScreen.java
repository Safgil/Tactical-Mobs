package dev.tacticalmobs.client;

import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;

/** Настройка HUD: панели перетаскиваются мышью, размеры меняются ползунками. */
public final class HudEditScreen extends Screen {
    /** Пока экран открыт, обычный HUD мода не рисуется, чтобы не двоился с образцами. */
    static boolean open;

    private enum Panel { NONE, NOISE, THREAT, COMBO }

    private Panel dragged = Panel.NONE;
    private int grabX, grabY;

    public HudEditScreen() {
        super(Component.translatable("tacticalmobs.screen.title"));
    }

    @Override
    protected void init() {
        open = true;
        clampAll();
        int x = width / 2 - 90;
        int y = height / 2 - 50;
        addRenderableWidget(new ScaleSlider(x, y, I18n.get("tacticalmobs.hud.noise"), NightComboHudConfig.noiseScale,
                v -> NightComboHudConfig.noiseScale = v));
        addRenderableWidget(new ScaleSlider(x, y + 24, I18n.get("tacticalmobs.hud.threat"), NightComboHudConfig.threatScale,
                v -> NightComboHudConfig.threatScale = v));
        addRenderableWidget(new ScaleSlider(x, y + 48, I18n.get("tacticalmobs.screen.combo"), NightComboHudConfig.comboScale,
                v -> NightComboHudConfig.comboScale = v));
        addRenderableWidget(Button.builder(Component.translatable("tacticalmobs.screen.reset"), b -> resetLayout())
                .bounds(x, y + 76, 88, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("tacticalmobs.screen.done"), b -> onClose())
                .bounds(x + 92, y + 76, 88, 20).build());
    }

    private void resetLayout() {
        NightComboHudConfig.noiseScale = NightComboHudConfig.threatScale = NightComboHudConfig.comboScale = 100;
        NightComboHudConfig.threatX = 10;
        NightComboHudConfig.threatY = 10;
        NightComboHudConfig.noiseX = 10;
        NightComboHudConfig.noiseY = 46;
        NightComboHudConfig.rightOffset = 10;
        NightComboHudConfig.topOffset = 10;
        rebuildWidgets();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(font, I18n.get("tacticalmobs.screen.hint"), width / 2, height / 2 - 68, 0xFFFFFFFF);
        NoiseHud.drawNoise(graphics, 20f, 3);
        NoiseHud.drawThreat(graphics, 8);
        NightComboHud.draw(graphics);
    }

    /** {левый край, верх, ширина, высота} панели в координатах экрана. */
    private int[] bounds(Panel panel) {
        if (panel == Panel.COMBO) {
            float s = NightComboHudConfig.comboScale / 100f;
            return new int[] {NightComboHud.left(width), NightComboHudConfig.topOffset,
                    Math.round(NightComboHudConfig.width * s), Math.round(NightComboHudConfig.height * s)};
        }
        boolean noise = panel == Panel.NOISE;
        float s = (noise ? NightComboHudConfig.noiseScale : NightComboHudConfig.threatScale) / 100f;
        int x = noise ? NightComboHudConfig.noiseX : NightComboHudConfig.threatX;
        int y = noise ? NightComboHudConfig.noiseY : NightComboHudConfig.threatY;
        return new int[] {x - Math.round(NoiseHud.LEFT * s), y - Math.round(NoiseHud.TOP * s),
                Math.round(NoiseHud.PANEL_W * s), Math.round(NoiseHud.PANEL_H * s)};
    }

    /** Ставит левый верхний угол панели в (left, top), не выпуская её за экран. */
    private void move(Panel panel, int left, int top) {
        int[] b = bounds(panel);
        left = Math.max(0, Math.min(left, width - b[2]));
        top = Math.max(0, Math.min(top, height - b[3]));
        if (panel == Panel.COMBO) {
            NightComboHudConfig.rightOffset = Math.max(0, width - b[2] - left);
            NightComboHudConfig.topOffset = top;
            return;
        }
        boolean noise = panel == Panel.NOISE;
        float s = (noise ? NightComboHudConfig.noiseScale : NightComboHudConfig.threatScale) / 100f;
        int x = left + Math.round(NoiseHud.LEFT * s);
        int y = top + Math.round(NoiseHud.TOP * s);
        if (noise) {
            NightComboHudConfig.noiseX = x;
            NightComboHudConfig.noiseY = y;
        } else {
            NightComboHudConfig.threatX = x;
            NightComboHudConfig.threatY = y;
        }
    }

    private void clampAll() {
        for (Panel panel : Panel.values()) {
            if (panel == Panel.NONE) continue;
            int[] b = bounds(panel);
            move(panel, b[0], b[1]);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        if (event.button() != 0) return false;
        for (Panel panel : new Panel[] {Panel.COMBO, Panel.THREAT, Panel.NOISE}) {
            int[] b = bounds(panel);
            if (event.x() >= b[0] && event.x() < b[0] + b[2] && event.y() >= b[1] && event.y() < b[1] + b[3]) {
                dragged = panel;
                grabX = (int) event.x() - b[0];
                grabY = (int) event.y() - b[1];
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragged == Panel.NONE) return super.mouseDragged(event, dx, dy);
        move(dragged, (int) event.x() - grabX, (int) event.y() - grabY);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragged = Panel.NONE;
        return super.mouseReleased(event);
    }

    @Override
    public void removed() {
        open = false;
        NightComboHudConfig.save();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static final class ScaleSlider extends AbstractSliderButton {
        private static final int RANGE = NightComboHudConfig.MAX_SCALE - NightComboHudConfig.MIN_SCALE;
        private final String name;
        private final IntConsumer setter;

        ScaleSlider(int x, int y, String name, int percent, IntConsumer setter) {
            super(x, y, 180, 20, Component.empty(), (percent - NightComboHudConfig.MIN_SCALE) / (double) RANGE);
            this.name = name;
            this.setter = setter;
            updateMessage();
        }

        private int percent() {
            return NightComboHudConfig.MIN_SCALE + (int) Math.round(value * RANGE);
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(name + ": " + percent() + "%"));
        }

        @Override
        protected void applyValue() {
            setter.accept(percent());
        }
    }
}
