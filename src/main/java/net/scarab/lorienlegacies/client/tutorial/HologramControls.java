package net.scarab.lorienlegacies.client.tutorial;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/**
 * The hologram's controls (REBORN_PLAN.md, piece 18; the user, 24 Dec 2026: "make it also possible to change the
 * speed faster and slower of a slider when it appears, the hologram, and also make it possible to rewind and
 * forward and pause"). A bar at the top of the screen, open while a hologram plays: back 5 seconds, pause / play,
 * forward 5 seconds, a speed slider (a quarter to twice the scene's pace) and close, under it how far the scene
 * is. The game goes on behind it. Keys too: space pauses, the arrows go back and forward, up and down change the
 * speed. Escape or close ends the hologram; the bar goes when the hologram ends. In VR it is a screen like the
 * game's own, pointed at and clicked with the controller.
 */
public final class HologramControls extends Screen {
    private static final int BUTTON = 20;
    private static final int GAP = 4;
    private static final int SLIDER = 110;
    private static final int TOP = 8;

    private Button pause;

    public HologramControls() {
        super(Component.translatable("tutorial.lorienlegacies.controls"));
    }

    @Override
    protected void init() {
        int width = BUTTON * 2 + 40 + SLIDER + BUTTON + GAP * 4 + 40;
        int x = (this.width - width) / 2;
        addRenderableWidget(Button.builder(Component.literal("<< 5s"), b -> back()).bounds(x, TOP, 40, BUTTON).build());
        x += 40 + GAP;
        pause = addRenderableWidget(Button.builder(pauseLabel(), b -> togglePause()).bounds(x, TOP, 40, BUTTON).build());
        x += 40 + GAP;
        addRenderableWidget(Button.builder(Component.literal("5s >>"), b -> forward()).bounds(x, TOP, 40, BUTTON).build());
        x += 40 + GAP;
        addRenderableWidget(new Speed(x, TOP, SLIDER, BUTTON));
        x += SLIDER + GAP;
        addRenderableWidget(Button.builder(Component.literal("X"), b -> onClose()).bounds(x, TOP, BUTTON, BUTTON)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("tutorial.lorienlegacies.controls.close")))
                .build());
    }

    private static Component pauseLabel() {
        return Component.translatable(Hologram.paused() ? "tutorial.lorienlegacies.controls.play" : "tutorial.lorienlegacies.controls.pause");
    }

    private void togglePause() {
        Hologram.pause(!Hologram.paused());
        pause.setMessage(pauseLabel());
    }

    private static void back() {
        Script script = Hologram.script();
        if (script != null) {
            Hologram.seek(script.time() - Hologram.JUMP);
        }
    }

    private static void forward() {
        Script script = Hologram.script();
        if (script != null) {
            Hologram.seek(script.time() + Hologram.JUMP);
        }
    }

    @Override
    public void tick() {
        if (!Hologram.showing()) {
            minecraft.setScreen(null);
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        switch (key) {
            case GLFW.GLFW_KEY_SPACE -> togglePause();
            case GLFW.GLFW_KEY_LEFT -> back();
            case GLFW.GLFW_KEY_RIGHT -> forward();
            case GLFW.GLFW_KEY_UP -> step(1);
            case GLFW.GLFW_KEY_DOWN -> step(-1);
            default -> {
                return super.keyPressed(key, scan, modifiers);
            }
        }
        return true;
    }

    private void step(int by) {
        int at = Speed.index(Hologram.speed());
        Hologram.speed(Hologram.SPEEDS[Mth.clamp(at + by, 0, Hologram.SPEEDS.length - 1)]);
        rebuildWidgets();
    }

    /** Escape or close: the hologram ends. */
    @Override
    public void onClose() {
        Hologram.stop();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        // no darkening: the hologram and the world stay in full view
        Script script = Hologram.script();
        if (script != null) {
            int width = 260;
            int x = (this.width - width) / 2;
            int y = TOP + BUTTON + 5;
            float done = script.length() <= 0 ? 0.0F : Mth.clamp(script.time() / (float) script.length(), 0.0F, 1.0F);
            graphics.fill(x, y, x + width, y + 3, 0x80000000);
            graphics.fill(x, y, x + (int) (width * done), y + 3, 0xFF000000 | script.stage.legacy.color);
            String time = seconds(script.time()) + " / " + seconds(script.length());
            graphics.drawCenteredString(font, time, this.width / 2, y + 6, 0xFFFFFF);
        }
        super.render(graphics, mouseX, mouseY, partial);
    }

    /** Ticks of the scene as minutes and seconds at its own pace (1x). */
    private static String seconds(int ticks) {
        Script script = Hologram.script();
        float pace = script == null ? 1.0F : script.pace;
        int s = Math.round(ticks / 20.0F / pace);
        return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
    }

    /** The speed slider, in the steps of {@link Hologram#SPEEDS}. */
    private static final class Speed extends AbstractSliderButton {
        Speed(int x, int y, int width, int height) {
            super(x, y, width, height, Component.empty(), index(Hologram.speed()) / (double) (Hologram.SPEEDS.length - 1));
            updateMessage();
        }

        static int index(float speed) {
            int best = 0;
            for (int i = 0; i < Hologram.SPEEDS.length; i++) {
                if (Math.abs(Hologram.SPEEDS[i] - speed) < Math.abs(Hologram.SPEEDS[best] - speed)) {
                    best = i;
                }
            }
            return best;
        }

        private float chosen() {
            return Hologram.SPEEDS[(int) Math.round(value * (Hologram.SPEEDS.length - 1))];
        }

        @Override
        protected void updateMessage() {
            float speed = chosen();
            String shown = speed == (int) speed ? String.valueOf((int) speed) : String.valueOf(speed);
            setMessage(Component.translatable("tutorial.lorienlegacies.controls.speed", shown));
        }

        @Override
        protected void applyValue() {
            Hologram.speed(chosen());
        }
    }
}
