package net.scarab.lorienlegacies.client.radial;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.scarab.lorienlegacies.LorienLegacies;
import net.scarab.lorienlegacies.client.StaminaBarTexture;
import net.scarab.lorienlegacies.client.tutorial.Hologram;
import net.scarab.lorienlegacies.client.tutorial.Tutorials;
import net.scarab.lorienlegacies.client.vr.Vr;
import net.scarab.lorienlegacies.client.vr.VrPanel;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.network.Packets;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The radial menu: hold R, steer with the mouse, let go of R to choose (or left-click to choose and keep
 * it open). It closes only when R is let go.
 *
 * <p>Organic, not technological (REBORN_PLAN.md, piece 2): only the icons, in a circle, with no frames
 * or lines around them. Each legacy owns a direction: a passive on the inner circle, the other abilities
 * on the outer circle in the same direction, and the gaps between legacies tell the groups apart. Only
 * abilities are shown, never a legacy's own icon (piece 4); Ximic, with no ability, shows its own icon.
 * Some abilities' pictures are their legacy's (tools/gen_icons.py, SHARED). What you
 * point at, and what is switched on, glows softly in the legacy's colour. It opens like a ripple from
 * the centre outward and closes back into the centre, quickly, and never holds up the controls: you can
 * choose while it opens, and the camera is free the moment R is let go. Choosing hums.
 *
 * <p>In VR (REBORN_PLAN.md, pieces 10 and 11) the same menu hangs in the air in front of you (a {@link VrPanel}),
 * not on the HUD, follows your look, and your main hand points at it. A quick tap of the key leaves it open, for
 * controller buttons that cannot be held (Vivecraft's own button menu): then the trigger chooses and closes it, or on nothing just closes it.
 *
 * <p>Sizes are in "menu units" (GUI pixels before the menu is fitted to the screen).
 */
public final class RadialMenu {
    private static final ResourceLocation GLOW = texture("glow");
    private static final ResourceLocation HAZE = texture("haze");
    private static final ResourceLocation POINTER = texture("pointer");

    private static final float TAU = (float) (Math.PI * 2.0);
    static final float CENTRE_RADIUS = 22.0F;
    /** The stamina number: the experience level's green (as the game draws it) turned blue like the bar. */
    public static final int NUMBER_BLUE = StaminaBarTexture.blue(0x80FF20);
    static final int EXHAUSTED_RED = 0xFF6060;
    static final float NUMBER_SCALE = 1.5F;
    /** How big the icons are drawn on the inner and the outer circle. */
    public static final float INNER_SIZE = 24.0F;
    public static final float OUTER_SIZE = 28.0F;
    private static final float MIN_INNER_RADIUS = 50.0F;
    private static final float RING_GAP = 42.0F;
    private static final float SPACING = 4.0F;
    /** Room between two legacies' groups, in ability slots. */
    private static final float GROUP_GAP = 0.5F;
    /** How far past the outer circle the pointer may go: a flick stays on the outer circle. */
    private static final float POINTER_MARGIN = 16.0F;
    /** Pointer travel per pixel of mouse movement, at the default mouse sensitivity. */
    private static final double POINTER_SPEED = 0.3;
    /** The ripple: the outer circle starts this much later than the inner one, then takes APPEAR_MS. */
    private static final float RIPPLE_IN_MS = 90.0F;
    private static final float APPEAR_MS = 120.0F;
    private static final float RIPPLE_OUT_MS = 60.0F;
    private static final float VANISH_MS = 90.0F;
    /** Room kept above the menu for the caption (three lines of text). */
    private static final float CAPTION_ROOM = 37.0F;

    /** The hum's pitch when the menu opens, and when it closes without choosing anything. */
    private static final float OPEN_PITCH = 1.0F;
    private static final float CLOSE_PITCH = 0.9F;
    /** VR: blocks to a menu unit, and the most the menu may reach from its middle (blocks). */
    public static final float VR_UNIT = 0.0058F;
    public static final float VR_REACH = 0.62F;
    /** VR: pointing further out than this, in menu extents, points at nothing. */
    private static final float VR_POINTING = 1.5F;
    /** VR: the key let go this soon was a tap: the menu stays open. */
    private static final long VR_TAP_MS = 300;
    /** VR: text is this much bigger than on the screen, but a line no wider than this (menu units). */
    private static final float VR_TEXT = 1.35F;
    private static final float VR_TEXT_WIDTH = 290.0F;
    private static boolean open;
    private static long openedAt;
    private static long closedAt = -1;
    private static long lastFrame;
    private static double pointerX;
    private static double pointerY;
    @Nullable
    private static Entry hovered;
    private static final Map<String, Float> HOVER = new HashMap<>();
    /** The pointer is on the menu (always, but in VR when the hand points elsewhere). */
    private static boolean pointing;
    private static final VrPanel PANEL = new VrPanel();
    /** VR: this opening's key press has not been let go yet; and the menu stays open without the key. */
    private static boolean firstPress;
    private static boolean staysOpen;
    /** The menu is being drawn in the world (VR), not on the screen. */
    private static boolean inWorld;
    /** A tutorial started from the menu, which closed for it: it opens again only once the key is let go. */
    private static boolean waitForKeyUp;

    private RadialMenu() {
    }

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(LorienLegacies.MOD_ID, "textures/gui/radial/" + name + ".png");
    }

    // ===================================================================== layout

    /**
     * One icon: a passive (inner circle), another ability (outer circle), a legacy with no ability (inner), or a
     * legacy you do not have yet ({@code locked}: inner, its own picture in grey; piece 15).
     */
    public record Entry(Legacy legacy, @Nullable Ability ability, boolean inner, float angle, float radius, boolean locked) {
        public float x() {
            return Mth.cos(angle) * radius;
        }

        public float y() {
            return Mth.sin(angle) * radius;
        }

        public ResourceLocation icon() {
            return locked ? LockedIcons.of(legacy) : ability != null ? ability.icon() : legacy.icon();
        }

        /**
         * The name above the menu while this is pointed at, which also says whose it is: "Lumen:
         * Fireball", "Accelix: Superspeed"; a legacy with no ability (Ximic) is just its own name.
         */
        public Component name() {
            return ability == null ? legacy.displayName()
                    : Component.translatable("menu.lorienlegacies.name", legacy.displayName(), ability.displayName());
        }

        String key() {
            return (locked ? "locked:" : inner ? "inner:" : "outer:") + (ability != null ? ability.id : legacy.id);
        }
    }

    /**
     * One legacy's share of the circle: from {@code start}, {@code span} ability slots wide; its passive
     * (or, with no ability, itself) on the inner circle, its other abilities on the outer one.
     */
    public record Group(Legacy legacy, float start, int span, @Nullable Entry inner, List<Entry> outer) {
    }

    /**
     * Every icon for this player. The circle is cut into ability slots plus a gap after each legacy;
     * an inner icon sits in the middle of its legacy's slots. The circles grow just enough that
     * neighbours never touch.
     */
    public record Layout(List<Entry> entries, List<Group> groups, float innerRadius, float outerRadius,
                         float startAngle, float slotAngle, float slots) {
        boolean isEmpty() {
            return entries.isEmpty();
        }

        /** Distance from the centre to the outer edge of the outer icons. */
        float extent() {
            return outerRadius + OUTER_SIZE / 2.0F + 6.0F;
        }
    }

    /**
     * Every legacy has its group, in the same order always: yours with their abilities, and those you do not have
     * yet as one grey icon each on the inner circle (piece 15), which tells how it is gained.
     */
    public static Layout layout(LegacyData data) {
        List<Legacy> all = Arrays.asList(Legacy.values());
        List<Entry> entries = new ArrayList<>();
        List<Group> groups = new ArrayList<>();
        float slots = all.stream().mapToInt(legacy -> span(data, legacy)).sum() + GROUP_GAP * all.size();
        float slotAngle = TAU / slots;
        float inner = Math.max(MIN_INNER_RADIUS, (INNER_SIZE + SPACING) / ((1.0F + GROUP_GAP) * slotAngle));
        float outer = Math.max(inner + RING_GAP, (OUTER_SIZE + SPACING) / slotAngle);
        // the first legacy's group is centred at the top
        float start = (float) (-Math.PI / 2.0) - span(data, all.get(0)) * slotAngle / 2.0F;
        float at = 0.0F;
        for (Legacy legacy : all) {
            if (!data.has(legacy)) {
                Entry locked = new Entry(legacy, null, true, start + (at + 0.5F) * slotAngle, inner, true);
                entries.add(locked);
                groups.add(new Group(legacy, at, 1, locked, List.of()));
                at += 1 + GROUP_GAP;
                continue;
            }
            List<Ability> abilities = outerAbilities(legacy);
            int span = span(data, legacy);
            Ability passive = passive(legacy);
            Entry own = null;
            if (passive != null || legacy.abilities().isEmpty()) {
                own = new Entry(legacy, passive, true, start + (at + span / 2.0F) * slotAngle, inner, false);
                entries.add(own);
            }
            List<Entry> outerEntries = new ArrayList<>();
            for (int i = 0; i < abilities.size(); i++) {
                Entry entry = new Entry(legacy, abilities.get(i), false, start + (at + i + 0.5F) * slotAngle, outer, false);
                entries.add(entry);
                outerEntries.add(entry);
            }
            groups.add(new Group(legacy, at, span, own, outerEntries));
            at += span + GROUP_GAP;
        }
        return new Layout(entries, groups, inner, outer, start, slotAngle, slots);
    }

    private static int span(LegacyData data, Legacy legacy) {
        return data.has(legacy) ? Math.max(1, outerAbilities(legacy).size()) : 1;
    }

    private static List<Ability> outerAbilities(Legacy legacy) {
        return legacy.abilities().stream().filter(ability -> !ability.isPassive()).toList();
    }

    @Nullable
    private static Ability passive(Legacy legacy) {
        return legacy.abilities().stream().filter(Ability::isPassive).findFirst().orElse(null);
    }

    /**
     * The icon under the pointer: the direction picks the legacy and the slot (a gap belongs half to
     * each neighbour), the distance picks the circle. A legacy with nothing on the outer circle answers
     * on both; where a legacy has nothing on the inner circle, the inner half points at nothing.
     */
    @Nullable
    public static Entry pick(Layout layout, double x, double y) {
        double distance = Math.hypot(x, y);
        if (layout.isEmpty() || distance < CENTRE_RADIUS * 0.75) {
            return null;
        }
        float at = Mth.positiveModulo((float) Math.atan2(y, x) - layout.startAngle(), TAU) / layout.slotAngle();
        Group chosen = layout.groups().get(0);
        for (Group group : layout.groups()) {
            if (at >= group.start() - GROUP_GAP / 2.0F) {
                chosen = group;
            }
        }
        if (at >= layout.slots() - GROUP_GAP / 2.0F) {
            chosen = layout.groups().get(0); // the gap before the first group, coming round the circle
        }
        boolean outerCircle = distance >= (layout.innerRadius() + layout.outerRadius()) / 2.0F;
        if (!outerCircle || chosen.outer().isEmpty()) {
            return chosen.inner();
        }
        int slot = Mth.clamp((int) Math.floor(at - chosen.start()), 0, chosen.outer().size() - 1);
        return chosen.outer().get(slot);
    }

    // ===================================================================== input

    /** Open for input. The menu may still be fading out after this is false. */
    public static boolean isOpen() {
        return open;
    }

    /** Still on screen: open, or fading back into the centre. */
    public static boolean isVisible() {
        return open || (closedAt >= 0 && Util.getMillis() - closedAt < RIPPLE_OUT_MS + VANISH_MS);
    }

    /** End of every client tick: the menu opens while the key is held and chooses when it is let go. */
    public static void tick(Minecraft mc, boolean keyDown) {
        if (mc.player == null || mc.screen != null) {
            close();
            return;
        }
        if (waitForKeyUp) {
            waitForKeyUp = keyDown;
            return;
        }
        if (keyDown && !open) {
            Hologram.stop(); // opening the menu ends a tutorial that is playing
            open = true;
            openedAt = Util.getMillis();
            closedAt = -1;
            pointerX = 0.0;
            pointerY = 0.0;
            hovered = null;
            pointing = true;
            firstPress = true;
            staysOpen = false;
            PANEL.placeInFront();
            HOVER.clear();
            // a button held when the menu opened must not stay held: the menu takes the clicks now
            mc.options.keyAttack.setDown(false);
            mc.options.keyUse.setDown(false);
            hum(mc, OPEN_PITCH);
        } else if (keyDown) {
            staysOpen = false; // pressed again: let go to choose
        } else if (open && !staysOpen) {
            if (firstPress && Vr.active() && Util.getMillis() - openedAt < VR_TAP_MS) {
                firstPress = false;
                staysOpen = true;
                return;
            }
            // letting go on an icon chooses it, and its hum is the closing hum: one hum, not two
            if (!choose(mc, hovered)) {
                hum(mc, CLOSE_PITCH);
            }
            close();
        }
    }

    public static void close() {
        if (open) {
            closedAt = Util.getMillis();
        }
        open = false;
        staysOpen = false;
    }

    /**
     * VR, start of every client tick: controller buttons can press the game's attack and use keys without a mouse
     * button, so while the menu is open their presses are taken here, before the game acts on them.
     */
    public static void takeVrPresses(Minecraft mc) {
        if (!open || !Vr.active()) {
            return;
        }
        boolean trigger = false;
        while (mc.options.keyAttack.consumeClick()) {
            trigger = true;
        }
        boolean use = false;
        while (mc.options.keyUse.consumeClick()) {
            use = true; // how the ability pointed at is used (piece 15), like a right-click
        }
        mc.options.keyAttack.setDown(false);
        mc.options.keyUse.setDown(false);
        if (trigger) {
            click(0);
        } else if (use) {
            click(1);
        }
    }

    /** Mouse movement while open (MouseHandlerMixin): steers the pointer instead of the camera. */
    public static void onMouseMove(double dx, double dy) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || Vr.active()) {
            return; // in VR the hand points
        }
        double sensitivity = mc.options.sensitivity().get() * 0.6 + 0.2;
        double speed = sensitivity * sensitivity * sensitivity * 8.0 * POINTER_SPEED;
        movePointer(pointerX + dx * speed, pointerY + dy * speed);
    }

    /**
     * A mouse button while open (MouseHandlerMixin): left chooses and the menu stays open. Every button
     * is swallowed while the menu is open, so none attacks or uses an item; only letting go of R closes it
     * (or, left open by a tap in VR, this does). Piece 15: any click on a legacy you do not have yet shows how it
     * is gained, and a right-click on an ability shows how it is used; the menu closes for the hologram.
     */
    public static void click(int button) {
        Minecraft mc = Minecraft.getInstance();
        Entry entry = hovered;
        if (entry != null && (entry.locked() || button == 1) && tutorial(mc, entry)) {
            return;
        }
        if (button != 0) {
            return;
        }
        boolean chosen = choose(mc, entry);
        if (staysOpen) {
            if (!chosen) {
                hum(mc, CLOSE_PITCH);
            }
            close();
        }
    }

    /** Puts the pointer on an icon (tests). */
    public static void pointAt(Entry entry) {
        movePointer(entry.x(), entry.y());
    }

    /** Where the pointer is, in menu units (tests). */
    public static Vector2f pointer() {
        return new Vector2f((float) pointerX, (float) pointerY);
    }

    /** Which way the VR menu faces from the eyes (tests). */
    public static Vector3f vrFacing() {
        return PANEL.facing();
    }

    @Nullable
    public static Entry hovered() {
        return hovered;
    }

    private static void movePointer(double x, double y) {
        Minecraft mc = Minecraft.getInstance();
        Layout layout = layout(Legacies.data(mc.player));
        double max = layout.outerRadius() + OUTER_SIZE / 2.0F + POINTER_MARGIN;
        double length = Math.hypot(x, y);
        if (length > max) {
            x *= max / length;
            y *= max / length;
        }
        pointerX = x;
        pointerY = y;
        hovered = pick(layout, x, y);
    }

    /** Plays the tutorial of what is pointed at and closes the menu for it. False when it has none (yet). */
    private static boolean tutorial(Minecraft mc, Entry entry) {
        boolean shown = entry.locked() ? Tutorials.showGain(entry.legacy())
                : entry.ability() != null && Tutorials.showUse(entry.ability());
        if (shown) {
            hum(mc, 1.1F);
            close();
            waitForKeyUp = true;
        }
        return shown;
    }

    /** Sends the choice and hums: a lower hum when it switches something off. False when nothing was chosen. */
    private static boolean choose(Minecraft mc, @Nullable Entry entry) {
        if (entry == null || entry.ability() == null) {
            return false;
        }
        Ability ability = entry.ability();
        boolean switchingOff = ability.kind != Ability.Kind.ONE_SHOT && Legacies.data(mc.player).isOn(ability);
        ClientPlayNetworking.send(new Packets.Choose(ability.id));
        hum(mc, switchingOff ? 0.8F : 1.0F);
        return true;
    }

    /** The menu's hum (also on opening and closing, the user, 4 Dec 2026), a touch of random pitch each time. */
    private static void hum(Minecraft mc, float pitch) {
        float varied = pitch + (mc.player.getRandom().nextFloat() - 0.5F) * 0.06F;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(ModContent.MENU_CHOOSE, varied, 1.0F));
    }

    // ===================================================================== drawing

    /** On the screen, with the HUD. */
    public static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (!isVisible() || mc.player == null || Vr.active()) {
            return;
        }
        Layout layout = layout(Legacies.data(mc.player));
        float scale = Math.min(1.0F, Math.min(g.guiWidth() / 2.0F - 4.0F, g.guiHeight() / 2.0F - CAPTION_ROOM) / layout.extent());
        int captionY = Math.max(2, (int) (g.guiHeight() / 2.0F - layout.extent() * scale - CAPTION_ROOM + 2.0F));
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(g.guiWidth() / 2.0F, g.guiHeight() / 2.0F, 0.0F);
        pose.scale(scale, scale, 1.0F);
        float whole = drawMenu(g, mc, layout);
        pose.popPose();
        pose.pushPose();
        pose.translate(g.guiWidth() / 2, captionY, 400.0F);
        drawCaption(g, mc.font, Legacies.data(mc.player), layout, whole);
        pose.popPose();
        endDrawing();
    }

    /** VR: in the world, in front of the player; drawn over everything, once for each eye (and mirror). */
    public static void renderInVr(WorldRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        if (!isVisible() || mc.player == null || !Vr.active()) {
            return;
        }
        Layout layout = layout(Legacies.data(mc.player));
        float unit = Math.min(VR_UNIT, VR_REACH / layout.extent());
        // the same time for every draw of one frame (each eye, the mirror): it follows the look once a frame
        PANEL.follow(mc.player.tickCount + (double) context.tickDelta());
        Matrix4f panel = PANEL.matrix(context.camera().getPosition(), unit);
        if (panel == null) {
            return;
        }
        if (open && Vr.ownEyes()) {
            pointWithHand(layout, unit);
        }
        mc.renderBuffers().bufferSource().endBatch();
        GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        PoseStack pose = g.pose();
        pose.mulPoseMatrix(context.matrixStack().last().pose());
        pose.mulPoseMatrix(panel);
        inWorld = true;
        RenderSystem.disableCull();
        float whole = drawMenu(g, mc, layout);
        pose.translate(0.0F, -layout.extent() - CAPTION_ROOM * VR_TEXT + 2.0F, 0.0F);
        drawCaption(g, mc.font, Legacies.data(mc.player), layout, whole);
        RenderSystem.enableCull();
        inWorld = false;
        endDrawing();
    }

    private static void pointWithHand(Layout layout, float unit) {
        Entry before = hovered;
        Vector2f at = PANEL.pointedAt(unit);
        pointing = at != null && at.length() < layout.extent() * VR_POINTING;
        movePointer(pointing ? at.x : 0.0, pointing ? at.y : 0.0);
        if (hovered != null && !hovered.equals(before)) {
            Vr.buzz(InteractionHand.MAIN_HAND, 0.01F, 0.3F);
        }
    }

    /** The menu round the origin, in menu units. Returns how far it has appeared, 0 to 1. */
    private static float drawMenu(GuiGraphics g, Minecraft mc, Layout layout) {
        LegacyData data = Legacies.data(mc.player);
        if (open) {
            hovered = pick(layout, pointerX, pointerY);
        }

        long now = Util.getMillis();
        float dt = lastFrame == 0 ? 0.0F : Math.min(0.1F, (now - lastFrame) / 1000.0F);
        lastFrame = now;
        float whole = open ? easeOut(Mth.clamp((now - openedAt) / (RIPPLE_IN_MS + APPEAR_MS), 0.0F, 1.0F))
                : 1.0F - Mth.clamp((now - closedAt) / (RIPPLE_OUT_MS + VANISH_MS), 0.0F, 1.0F);
        for (ResourceLocation texture : new ResourceLocation[]{GLOW, HAZE, POINTER}) {
            mc.getTextureManager().getTexture(texture).setFilter(true, false);
        }

        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        sprite(g, HAZE, 256, 0, 0, (layout.extent() + 40.0F) * 2.0F * (0.85F + 0.15F * whole), 0xFFFFFF, whole);
        for (Entry entry : layout.entries()) {
            if (entry != hovered) {
                drawEntry(g, data, layout, entry, dt, now);
            }
        }
        if (hovered != null) {
            drawEntry(g, data, layout, hovered, dt, now);
        }
        drawCentre(g, mc.font, data, whole);
        if (open && pointing) {
            additive(() -> sprite(g, POINTER, 32, (float) pointerX, (float) pointerY, 10.0F, 0xFFFFFF, 0.7F * whole));
        }
        return whole;
    }

    private static void endDrawing() {
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
    }

    /**
     * How far an icon has appeared, 0 to 1: opening, the ripple reaches the outer circle a little after
     * the inner one; closing, the outer circle goes first, back into the centre.
     */
    private static float appearance(Layout layout, Entry entry, long now) {
        float reach = entry.inner() ? 0.0F : 1.0F; // the inner circle is there at once
        if (open) {
            return Mth.clamp((now - openedAt - reach * RIPPLE_IN_MS) / APPEAR_MS, 0.0F, 1.0F);
        }
        return 1.0F - Mth.clamp((now - closedAt - (1.0F - reach) * RIPPLE_OUT_MS) / VANISH_MS, 0.0F, 1.0F);
    }

    private static void drawEntry(GuiGraphics g, LegacyData data, Layout layout, Entry entry, float dt, long now) {
        float shown = appearance(layout, entry, now);
        if (shown <= 0.0F) {
            return;
        }
        String key = entry.key();
        float hover = HOVER.getOrDefault(key, 0.0F);
        hover += ((entry == hovered && open ? 1.0F : 0.0F) - hover) * Math.min(1.0F, dt * 18.0F);
        HOVER.put(key, hover);

        Ability ability = entry.ability();
        boolean on = ability != null && data.isOn(ability);
        // opening the icons ripple outward with a little overshoot; closing they settle back inward
        float swell = open ? easeOutBack(shown) : shown;
        float drift = 0.82F + 0.18F * shown;
        // a slow, faint breath, so the circle never looks frozen
        float breath = 0.6F * Mth.sin(now / 900.0F + entry.angle() * 3.0F);
        float x = Mth.cos(entry.angle()) * (entry.radius() * drift + breath);
        float y = Mth.sin(entry.angle()) * (entry.radius() * drift + breath);
        float size = (entry.inner() ? INNER_SIZE : OUTER_SIZE) * (0.6F + 0.4F * swell) * (1.0F + 0.18F * hover);
        int color = entry.legacy().color;

        float glow = Math.max(on ? 0.42F + 0.14F * Mth.sin(now / 320.0F + entry.angle()) : 0.0F, hover * (entry.locked() ? 0.5F : 0.9F));
        if (glow > 0.01F) {
            additive(() -> sprite(g, GLOW, 128, x, y, size * 2.4F, color, glow * shown));
        }
        // dimmed while exhausted, except a free ability, which works on
        boolean stopped = data.exhausted() && (ability == null || !ability.free());
        if (entry.locked()) {
            // not yours yet: grey and dim, a little brighter while pointed at
            sprite(g, entry.icon(), 128, x, y, size, mix(0xFFFFFF, 0.55F + 0.3F * hover), shown * (0.6F + 0.3F * hover));
            return;
        }
        float bright = stopped ? 0.5F : ability == null ? 0.85F : 1.0F;
        sprite(g, entry.icon(), 128, x, y, size, mix(0xFFFFFF, bright), shown);
    }

    /**
     * The middle: what the pointer is on, larger; otherwise your stamina, drawn the way the game draws
     * your experience level (dark-outlined digits, in the stamina bar's blue). No frame around it.
     */
    private static void drawCentre(GuiGraphics g, Font font, LegacyData data, float whole) {
        if (hovered != null && open) {
            sprite(g, hovered.icon(), 128, 0, 0, CENTRE_RADIUS * 1.6F, 0xFFFFFF, whole);
            return;
        }
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(0.0F, 0.0F, 400.0F);
        pose.pushPose();
        pose.translate(0.0F, -8.0F, 0.0F);
        pose.scale(NUMBER_SCALE, NUMBER_SCALE, 1.0F);
        outlined(g, font, String.valueOf(Math.round(data.stamina())), data.exhausted() ? EXHAUSTED_RED : NUMBER_BLUE, whole);
        pose.popPose();
        pose.translate(0.0F, 6.0F, 0.0F);
        pose.scale(0.5F, 0.5F, 1.0F);
        centred(g, font, Component.translatable("menu.lorienlegacies.stamina"), 0, alphaColor(0x8090A8, whole));
        pose.popPose();
        RenderSystem.enableBlend();
    }

    /** Text centred on x 0, the way the game draws your experience level: a dark outline round it, no shadow. */
    private static void outlined(GuiGraphics g, Font font, String text, int rgb, float alpha) {
        int x = -font.width(text) / 2;
        int outline = alphaColor(0x000000, alpha);
        text(g, font, text, x + 1, 0, outline, false);
        text(g, font, text, x - 1, 0, outline, false);
        text(g, font, text, x, 1, outline, false);
        text(g, font, text, x, -1, outline, false);
        text(g, font, text, x, 0, alphaColor(rgb, alpha), false);
    }

    /**
     * Above the menu: what the pointer is on, whether it is on, what it does, and (piece 15) the click that shows its
     * tutorial. Up to three lines, from the origin down.
     */
    private static void drawCaption(GuiGraphics g, Font font, LegacyData data, Layout layout, float whole) {
        if (layout.isEmpty()) {
            centred(g, font, Component.translatable("menu.lorienlegacies.none"), 11, alphaColor(0xC0C8D8, whole));
        } else if (data.exhausted()) {
            // two lines, as for what the pointer is on: one line of it would not fit a small window
            List<Component> lines = exhaustedCaption(data);
            centred(g, font, lines.get(0).copy().withStyle(ChatFormatting.RED), 0, alphaColor(0xFFFFFF, whole));
            if (lines.size() > 1) {
                centred(g, font, lines.get(1), 11, alphaColor(0xC8D0DE, whole));
            }
        } else if (hovered == null || !open) {
            centred(g, font, Component.translatable(inWorld ? "menu.lorienlegacies.hint.vr" : "menu.lorienlegacies.hint"), 0, alphaColor(0x9AA4B8, whole));
        } else if (hovered.locked()) {
            // not yours yet: how it is gained, and that a click shows it (piece 15)
            Legacy legacy = hovered.legacy();
            Component name = Component.empty().append(legacy.displayName().copy().withStyle(ChatFormatting.BOLD))
                    .append(Component.translatable("menu.lorienlegacies.locked").withStyle(ChatFormatting.GRAY));
            centred(g, font, name, 0, alphaColor(legacy.color, whole));
            centred(g, font, Component.translatable("tutorial.lorienlegacies.how." + legacy.id), 11, alphaColor(0xC8D0DE, whole));
            if (Tutorials.hasGain(legacy)) {
                centred(g, font, Component.translatable(inWorld ? "menu.lorienlegacies.tutorial.gain.vr" : "menu.lorienlegacies.tutorial.gain"),
                        22, alphaColor(0x8C98B0, whole));
            }
        } else {
            Ability ability = hovered.ability();
            centred(g, font, hovered.name().copy().withStyle(ChatFormatting.BOLD), 0, alphaColor(hovered.legacy().color, whole));
            Component detail = ability == null
                    ? Component.translatable("legacy.lorienlegacies." + hovered.legacy().id + ".desc")
                    : Component.translatable("menu.lorienlegacies.state." + state(data, ability)).append(" · ").append(ability.description());
            centred(g, font, detail, 11, alphaColor(0xC8D0DE, whole));
            if (ability != null && Tutorials.hasUse(ability)) {
                centred(g, font, Component.translatable(inWorld ? "menu.lorienlegacies.tutorial.use.vr" : "menu.lorienlegacies.tutorial.use"),
                        22, alphaColor(0x8C98B0, whole));
            }
        }
    }

    private static String state(LegacyData data, Ability ability) {
        boolean on = data.isOn(ability);
        return switch (ability.kind) {
            case PASSIVE, SWITCH -> on ? "on" : "off";
            case LEFT_CLICK -> on ? "left" : "choose_left";
            case RIGHT_CLICK -> on ? "right" : "choose_right";
            case ONE_SHOT -> "use";
        };
    }

    // ===================================================================== helpers

    /** A line of text centred on x 0. */
    private static void centred(GuiGraphics g, Font font, Component line, int y, int color) {
        if (!inWorld) {
            g.drawCenteredString(font, line, 0, y, color);
            return;
        }
        int width = font.width(line);
        float fit = Math.min(VR_TEXT, VR_TEXT_WIDTH / width);
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(0.0F, y * VR_TEXT, 0.0F);
        pose.scale(fit, fit, 1.0F);
        seenThrough(g, font, line, -width / 2, 0, color, true);
        pose.popPose();
    }

    private static void text(GuiGraphics g, Font font, String text, int x, int y, int color, boolean shadow) {
        if (inWorld) {
            seenThrough(g, font, Component.literal(text), x, y, color, shadow);
        } else {
            g.drawString(font, text, x, y, color, shadow);
        }
    }

    /** Text in the world, over whatever is in front of it (the screen's own text hides behind things). */
    private static void seenThrough(GuiGraphics g, Font font, Component text, int x, int y, int color, boolean shadow) {
        MultiBufferSource.BufferSource buffers = g.bufferSource();
        font.drawInBatch(text, x, y, color, shadow, g.pose().last().pose(), buffers, Font.DisplayMode.SEE_THROUGH, 0, LightTexture.FULL_BRIGHT);
        buffers.endBatch();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
    }

    /** A square texture centred on (x, y), {@code size} across, tinted and faded. */
    private static void sprite(GuiGraphics g, ResourceLocation texture, int textureSize, float x, float y, float size, int rgb, float alpha) {
        Minecraft.getInstance().getTextureManager().getTexture(texture).setFilter(true, false);
        RenderSystem.setShaderColor(((rgb >> 16) & 255) / 255.0F, ((rgb >> 8) & 255) / 255.0F, (rgb & 255) / 255.0F, alpha);
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 0.0F);
        pose.scale(size / textureSize, size / textureSize, 1.0F);
        g.blit(texture, -textureSize / 2, -textureSize / 2, 0, 0, textureSize, textureSize, textureSize, textureSize);
        pose.popPose();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Draws with light added to what is behind (glows). */
    private static void additive(Runnable draw) {
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        draw.run();
        RenderSystem.defaultBlendFunc();
    }

    /**
     * The caption while exhausted, one or two lines: until when, and the free abilities you have on, which
     * work on (Ability.free); with none, the one line that your legacies come back at 20.
     */
    public static List<Component> exhaustedCaption(LegacyData data) {
        List<Component> free = new ArrayList<>();
        for (Ability ability : Ability.values()) {
            if (ability.free() && data.isOn(ability)) {
                free.add(ability.displayName());
            }
        }
        return switch (free.size()) {
            case 0 -> List.of(Component.translatable("menu.lorienlegacies.exhausted"));
            case 1 -> List.of(Component.translatable("menu.lorienlegacies.exhausted.until"),
                    Component.translatable("menu.lorienlegacies.exhausted.free_one", free.get(0)));
            default -> List.of(Component.translatable("menu.lorienlegacies.exhausted.until"),
                    Component.translatable("menu.lorienlegacies.exhausted.free_two", free.get(0), free.get(1)));
        };
    }

    /** White dimmed to {@code bright} (an icon is drawn in its own colours, multiplied by this). */
    private static int mix(int rgb, float bright) {
        int r = (int) (((rgb >> 16) & 255) * bright);
        int gr = (int) (((rgb >> 8) & 255) * bright);
        int b = (int) ((rgb & 255) * bright);
        return (r << 16) | (gr << 8) | b;
    }

    private static int alphaColor(int rgb, float alpha) {
        return (Math.max(4, (int) (alpha * 255.0F)) << 24) | (rgb & 0xFFFFFF);
    }

    private static float easeOut(float t) {
        float u = 1.0F - t;
        return 1.0F - u * u * u;
    }

    /** Ease out with a small overshoot: the ripple's swell. */
    private static float easeOutBack(float t) {
        float c = 1.4F;
        float u = t - 1.0F;
        return 1.0F + (c + 1.0F) * u * u * u + c * u * u;
    }
}
