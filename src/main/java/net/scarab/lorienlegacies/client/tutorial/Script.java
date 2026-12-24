package net.scarab.lorienlegacies.client.tutorial;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.scarab.lorienlegacies.legacy.Legacy;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * One tutorial scene: a stage and what happens on it, tick by tick, with the words that go with it. Built once
 * when it starts (LumenScenes and the like), then played by the hologram.
 */
public final class Script {
    /** A line of words fades in over this long (ticks). */
    private static final int LINE_FADE = 6;

    final Stage stage;
    public final Component title;
    /** The tutorial it shows (tests): "gain.lumen", "use.lumen.pyrokinesis". */
    public final String id;
    private final List<Cue> cues = new ArrayList<>();
    private final List<Line> lines = new ArrayList<>();
    private int length;
    /** How fast it plays at the controls' 1x: the gain scenes a little slower (the user, 24 Dec 2026: too fast). */
    float pace = 1.0F;

    Script(String id, Legacy legacy, ClientLevel level, Component title) {
        this.id = id;
        this.stage = new Stage(legacy, level);
        this.title = title;
    }

    /** Something happens at tick {@code at}. */
    Script at(int at, Runnable action) {
        cues.add(new Cue(at, at, t -> action.run()));
        return this;
    }

    /** Every tick from {@code from} to {@code to} (both in), with the tick. */
    Script during(int from, int to, IntConsumer action) {
        cues.add(new Cue(from, to, action));
        return this;
    }

    /** Every {@code period} ticks from {@code from} to {@code to}. */
    Script every(int from, int to, int period, Runnable action) {
        return during(from, to, t -> {
            if ((t - from) % period == 0) {
                action.run();
            }
        });
    }

    /** An actor walks from where it is at {@code from} to (x, y, z) by {@code to}, at an even pace. */
    Script walk(Stage.Actor actor, int from, int to, float x, float y, float z) {
        float[] start = new float[3];
        return during(from, to, t -> {
            if (t == from) {
                start[0] = actor.x;
                start[1] = actor.y;
                start[2] = actor.z;
            }
            float k = (t - from + 1) / (float) (to - from + 1);
            actor.moveTo(Mth.lerp(k, start[0], x), Mth.lerp(k, start[1], y), Mth.lerp(k, start[2], z));
        });
    }

    /** The words from tick {@code from} on, until the next line. */
    Script line(int from, String key) {
        return line(from, Component.translatable(key));
    }

    Script line(int from, Component text) {
        lines.add(new Line(from, text));
        return this;
    }

    /** Plays it on to tick {@code t} at once, as it would have played (tests). */
    public void skipTo(int t) {
        while (stage.time < t && !done()) {
            tick();
        }
    }

    /** The ticks its lines start at, in order (tests). */
    public int[] lineTimes() {
        return lines.stream().mapToInt(line -> line.from).toArray();
    }

    /** It ends at this tick. */
    Script length(int ticks) {
        this.length = ticks;
        return this;
    }

    // ------------------------------------------------------------------ playing

    void tick() {
        stage.tick();
        int t = stage.time;
        for (Cue cue : cues) {
            if (t >= cue.from && t <= cue.to) {
                cue.action.accept(t);
            }
        }
    }

    public boolean done() {
        return stage.time >= length;
    }

    /** Ticks it has played (tests). */
    public int time() {
        return stage.time;
    }

    public int length() {
        return length;
    }

    @Nullable
    public Component line() {
        Line now = current();
        return now != null ? now.text : null;
    }

    float lineAlpha(float partial) {
        Line now = current();
        return now == null ? 0.0F : Mth.clamp((stage.time + partial - now.from) / LINE_FADE, 0.0F, 1.0F);
    }

    @Nullable
    private Line current() {
        Line now = null;
        for (Line line : lines) {
            if (stage.time >= line.from) {
                now = line;
            }
        }
        return now;
    }

    private record Cue(int from, int to, IntConsumer action) {
    }

    private record Line(int from, Component text) {
    }
}
