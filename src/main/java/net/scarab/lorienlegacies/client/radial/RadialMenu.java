package net.scarab.lorienlegacies.client.radial;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.scarab.lorienlegacies.LorienLegacies;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.network.Packets;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The radial menu: hold R, steer with the mouse, release R to choose (or left-click to choose and keep
 * the menu open). It closes only when R is let go.
 *
 * <p>Everything you have is on one screen. Each legacy owns a direction: its own diamond sits on the
 * inner ring (its passive, switched by choosing it) and its abilities on the outer ring in the same
 * direction, so a flick of the mouse toward a legacy lands on its abilities and a smaller move on the
 * legacy itself. The camera holds still while the menu is open and you keep walking.
 *
 * <p>Drawn from the textures made by tools/gen_textures.py; sizes are in "menu units" (GUI pixels
 * before the menu is fitted to the screen).
 */
public final class RadialMenu {
    private static final ResourceLocation BACKDROP = texture("backdrop");
    private static final ResourceLocation RING = texture("ring");
    private static final ResourceLocation RING_TICKS = texture("ring_ticks");
    private static final ResourceLocation BODY = texture("diamond_body");
    private static final ResourceLocation RIM = texture("diamond_rim");
    private static final ResourceLocation GLOW = texture("diamond_glow");
    private static final ResourceLocation HUB = texture("hub");
    private static final ResourceLocation SECTOR = texture("sector");
    private static final ResourceLocation POINTER = texture("pointer");
    private static final ResourceLocation[] TEXTURES = {BACKDROP, RING, RING_TICKS, BODY, RIM, GLOW, HUB, SECTOR, POINTER};

    private static final float TAU = (float) (Math.PI * 2.0);
    static final float HUB_RADIUS = 24.0F;
    static final float INNER_SIZE = 26.0F;
    static final float OUTER_SIZE = 30.0F;
    private static final float MIN_INNER_RADIUS = 50.0F;
    private static final float RING_GAP = 42.0F;
    private static final float SPACING = 6.0F;
    /** How far past the outer ring the pointer may go: a flick stays on the outer ring. */
    private static final float POINTER_MARGIN = 16.0F;
    /** Pointer travel per pixel of mouse movement, at the default mouse sensitivity. */
    private static final double POINTER_SPEED = 0.3;
    private static final float OPEN_MILLIS = 140.0F;
    private static final int RING_COLOR = 0xC0D8FF;
    /** Room kept above the menu for the caption (two lines of text). */
    private static final float CAPTION_ROOM = 26.0F;

    private static boolean open;
    private static long openedAt;
    private static long lastFrame;
    private static double pointerX;
    private static double pointerY;
    @Nullable
    private static Entry hovered;
    private static final Map<String, Float> HOVER = new HashMap<>();

    private RadialMenu() {
    }

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(LorienLegacies.MOD_ID, "textures/gui/radial/" + name + ".png");
    }

    // ===================================================================== layout

    /** One diamond: a legacy (inner ring, its passive if it has one) or one of its abilities (outer ring). */
    public record Entry(Legacy legacy, @Nullable Ability ability, boolean inner, float angle, float radius) {
        public float x() {
            return Mth.cos(angle) * radius;
        }

        public float y() {
            return Mth.sin(angle) * radius;
        }

        String key() {
            return (inner ? "inner:" : "outer:") + (ability != null ? ability.id : legacy.id);
        }
    }

    /**
     * Every diamond for this player. The circle is cut into equal slots, one per outer ability (at
     * least one per legacy); each legacy's diamond sits in the middle of its slots. The rings grow just
     * enough that neighbours never touch.
     */
    public record Layout(List<Entry> entries, Entry[] outerBySlot, Map<Legacy, Entry> innerByLegacy,
                         float innerRadius, float outerRadius, float startAngle, float slotAngle) {
        boolean isEmpty() {
            return entries.isEmpty();
        }

        /** Distance from the centre to the outermost decoration. */
        float extent() {
            return outerRadius + OUTER_SIZE / 2.0F + 14.0F;
        }
    }

    public static Layout layout(LegacyData data) {
        List<Legacy> owned = Arrays.stream(Legacy.values()).filter(data::has).toList();
        List<Entry> entries = new ArrayList<>();
        Map<Legacy, Entry> innerByLegacy = new EnumMap<>(Legacy.class);
        int slots = owned.stream().mapToInt(legacy -> Math.max(1, outerAbilities(legacy).size())).sum();
        if (slots == 0) {
            return new Layout(entries, new Entry[0], innerByLegacy, MIN_INNER_RADIUS, MIN_INNER_RADIUS + RING_GAP, 0.0F, TAU);
        }
        float slotAngle = TAU / slots;
        float inner = Math.max(MIN_INNER_RADIUS, (INNER_SIZE + SPACING) / slotAngle);
        float outer = Math.max(inner + RING_GAP, (OUTER_SIZE + SPACING) / slotAngle);
        // the first legacy's slots are centred at the top
        float start = (float) (-Math.PI / 2.0) - Math.max(1, outerAbilities(owned.get(0)).size()) * slotAngle / 2.0F;
        Entry[] outerBySlot = new Entry[slots];
        int slot = 0;
        for (Legacy legacy : owned) {
            List<Ability> abilities = outerAbilities(legacy);
            int span = Math.max(1, abilities.size());
            Entry legacyEntry = new Entry(legacy, passive(legacy), true, start + (slot + span / 2.0F) * slotAngle, inner);
            entries.add(legacyEntry);
            innerByLegacy.put(legacy, legacyEntry);
            for (int i = 0; i < span; i++) {
                Entry entry = i < abilities.size()
                        ? new Entry(legacy, abilities.get(i), false, start + (slot + i + 0.5F) * slotAngle, outer)
                        : legacyEntry; // a legacy with no abilities: its slot on the outer ring picks the legacy
                if (entry != legacyEntry) {
                    entries.add(entry);
                }
                outerBySlot[slot + i] = entry;
            }
            slot += span;
        }
        return new Layout(entries, outerBySlot, innerByLegacy, inner, outer, start, slotAngle);
    }

    private static List<Ability> outerAbilities(Legacy legacy) {
        return legacy.abilities().stream().filter(ability -> !ability.isPassive()).toList();
    }

    @Nullable
    private static Ability passive(Legacy legacy) {
        return legacy.abilities().stream().filter(Ability::isPassive).findFirst().orElse(null);
    }

    /** The diamond under the pointer: the direction picks the slot, the distance picks the ring. */
    @Nullable
    public static Entry pick(Layout layout, double x, double y) {
        double distance = Math.hypot(x, y);
        if (layout.isEmpty() || distance < HUB_RADIUS * 0.75) {
            return null;
        }
        float turned = Mth.positiveModulo((float) Math.atan2(y, x) - layout.startAngle(), TAU);
        int slot = Math.min(layout.outerBySlot().length - 1, (int) (turned / layout.slotAngle()));
        Entry outer = layout.outerBySlot()[slot];
        boolean outerRing = distance >= (layout.innerRadius() + layout.outerRadius()) / 2.0F;
        return outerRing ? outer : layout.innerByLegacy().get(outer.legacy());
    }

    // ===================================================================== input

    public static boolean isOpen() {
        return open;
    }

    /** End of every client tick: the menu opens while the key is held and chooses when it is let go. */
    public static void tick(Minecraft mc, boolean keyDown) {
        if (mc.player == null || mc.screen != null) {
            close();
            return;
        }
        if (keyDown && !open) {
            open = true;
            openedAt = Util.getMillis();
            pointerX = 0.0;
            pointerY = 0.0;
            hovered = null;
            HOVER.clear();
            // a button held when the menu opened must not stay held: the menu takes the clicks now
            mc.options.keyAttack.setDown(false);
            mc.options.keyUse.setDown(false);
        } else if (!keyDown && open) {
            choose(mc, hovered);
            close();
        }
    }

    public static void close() {
        open = false;
        hovered = null;
    }

    /** Mouse movement while open (MouseHandlerMixin): steers the pointer instead of the camera. */
    public static void onMouseMove(double dx, double dy) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        double sensitivity = mc.options.sensitivity().get() * 0.6 + 0.2;
        double speed = sensitivity * sensitivity * sensitivity * 8.0 * POINTER_SPEED;
        movePointer(pointerX + dx * speed, pointerY + dy * speed);
    }

    /**
     * A mouse button while open (MouseHandlerMixin): left chooses and the menu stays open. Every button
     * is swallowed while the menu is open, so none attacks or uses an item; only letting go of R closes it.
     */
    public static void click(int button) {
        if (button == 0) {
            choose(Minecraft.getInstance(), hovered);
        }
    }

    /** Puts the pointer on a diamond (tests). */
    public static void pointAt(Entry entry) {
        movePointer(entry.x(), entry.y());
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

    private static void choose(Minecraft mc, @Nullable Entry entry) {
        if (entry == null || entry.ability() == null) {
            return;
        }
        ClientPlayNetworking.send(new Packets.Choose(entry.ability().id));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.8F, 0.25F));
    }

    // ===================================================================== drawing

    public static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (!open || mc.player == null) {
            return;
        }
        LegacyData data = Legacies.data(mc.player);
        Layout layout = layout(data);
        hovered = pick(layout, pointerX, pointerY);

        long now = Util.getMillis();
        float dt = lastFrame == 0 ? 0.0F : Math.min(0.1F, (now - lastFrame) / 1000.0F);
        lastFrame = now;
        float appear = easeOut(Mth.clamp((now - openedAt) / OPEN_MILLIS, 0.0F, 1.0F));
        float fit = Math.min(g.guiWidth() / 2.0F - 4.0F, g.guiHeight() / 2.0F - CAPTION_ROOM) / layout.extent();
        float scale = Math.min(1.0F, fit) * (0.9F + 0.1F * appear);
        for (ResourceLocation texture : TEXTURES) {
            mc.getTextureManager().getTexture(texture).setFilter(true, false);
        }

        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(g.guiWidth() / 2.0F, g.guiHeight() / 2.0F, 0.0F);
        pose.scale(scale, scale, 1.0F);
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        float extent = layout.extent();
        sprite(g, BACKDROP, 256, 0, 0, (extent + 18.0F) * 2.0F, 0xFFFFFF, 0.92F * appear);
        drawRings(g, layout, now, appear);
        drawGroups(g, layout, appear);
        if (hovered != null) {
            additive(() -> {
                pose.pushPose();
                pose.mulPose(Axis.ZP.rotation((float) Math.atan2(pointerY, pointerX) + (float) (Math.PI / 2.0)));
                sprite(g, SECTOR, 256, 0, 0, (layout.outerRadius() + OUTER_SIZE) * 2.0F, hovered.legacy().color, 0.4F * appear);
                pose.popPose();
            });
        }
        for (Entry entry : layout.entries()) {
            if (entry != hovered) {
                drawEntry(g, data, entry, dt, now, appear);
            }
        }
        if (hovered != null) {
            drawEntry(g, data, hovered, dt, now, appear);
        }
        drawHub(g, mc.font, data, appear);
        additive(() -> sprite(g, POINTER, 32, (float) pointerX, (float) pointerY, 12.0F, 0xFFFFFF, 0.8F * appear));
        pose.popPose();

        drawCaption(g, mc.font, data, layout, scale, appear);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
    }

    /** Thin circles on both sides of each ring of diamonds, around the centre, and a slowly turning scale outside. */
    private static void drawRings(GuiGraphics g, Layout layout, long now, float appear) {
        float alpha = 0.22F * appear;
        ring(g, RING, HUB_RADIUS + 4.0F, alpha * 0.8F);
        if (!layout.isEmpty()) {
            ring(g, RING, layout.innerRadius() - INNER_SIZE / 2.0F - 4.0F, alpha);
            ring(g, RING, layout.innerRadius() + INNER_SIZE / 2.0F + 4.0F, alpha);
            ring(g, RING, layout.outerRadius() - OUTER_SIZE / 2.0F - 4.0F, alpha);
            ring(g, RING, layout.outerRadius() + OUTER_SIZE / 2.0F + 4.0F, alpha);
        }
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees((now % 120_000L) / 120_000.0F * 360.0F));
        ring(g, RING_TICKS, layout.extent(), alpha * 1.3F);
        pose.popPose();
    }

    /**
     * Each legacy's group, marked in its colour: a dotted arc along the ring lines on both sides of the
     * gap between its own diamond and its abilities.
     */
    private static void drawGroups(GuiGraphics g, Layout layout, float appear) {
        Entry[] slots = layout.outerBySlot();
        int first = 0;
        for (int i = 1; i <= slots.length; i++) {
            if (i == slots.length || slots[i].legacy() != slots[first].legacy()) {
                float from = layout.startAngle() + (first + 0.12F) * layout.slotAngle();
                float to = layout.startAngle() + (i - 0.12F) * layout.slotAngle();
                int color = slots[first].legacy().color;
                arc(g, layout.innerRadius() + INNER_SIZE / 2.0F + 4.0F, from, to, color, 0.55F * appear);
                arc(g, layout.outerRadius() - OUTER_SIZE / 2.0F - 4.0F, from, to, color, 0.55F * appear);
                first = i;
            }
        }
    }

    private static void arc(GuiGraphics g, float radius, float from, float to, int color, float alpha) {
        int dots = Math.max(2, (int) ((to - from) * radius / 4.0F));
        additive(() -> {
            for (int i = 0; i <= dots; i++) {
                float angle = from + (to - from) * i / dots;
                sprite(g, POINTER, 32, Mth.cos(angle) * radius, Mth.sin(angle) * radius, 3.5F, color, alpha);
            }
        });
    }

    private static void ring(GuiGraphics g, ResourceLocation texture, float radius, float alpha) {
        sprite(g, texture, 512, 0, 0, radius * 2.0F / 0.985F, RING_COLOR, alpha);
    }

    private static void drawEntry(GuiGraphics g, LegacyData data, Entry entry, float dt, long now, float appear) {
        String key = entry.key();
        float hover = HOVER.getOrDefault(key, 0.0F);
        hover += ((entry == hovered ? 1.0F : 0.0F) - hover) * Math.min(1.0F, dt * 18.0F);
        HOVER.put(key, hover);

        Ability ability = entry.ability();
        boolean on = ability != null && data.isOn(ability);
        boolean usable = ability != null && !data.exhausted();
        float size = (entry.inner() ? INNER_SIZE : OUTER_SIZE) * (1.0F + 0.2F * hover);
        int color = entry.legacy().color;
        float x = entry.x();
        float y = entry.y();

        float glow = Math.max(on ? 0.4F + 0.15F * Mth.sin(now / 260.0F) : 0.0F, hover * 0.85F);
        if (glow > 0.01F) {
            additive(() -> sprite(g, GLOW, 128, x, y, size * 2.1F, color, glow * appear));
        }
        sprite(g, BODY, 128, x, y, size, 0xFFFFFF, appear);
        float rim = ability == null ? 0.3F + 0.5F * hover : on ? 1.0F : 0.5F + 0.5F * hover;
        sprite(g, RIM, 128, x, y, size, color, rim * appear);

        ItemStack icon = new ItemStack(ability != null ? ability.icon : entry.legacy().icon);
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, entry == hovered ? 60.0F : 0.0F);
        float iconScale = size * 0.6F / 16.0F;
        pose.scale(iconScale, iconScale, 1.0F);
        g.renderItem(icon, -8, -8);
        pose.popPose();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();

        if (!usable) {
            // exhausted, or a legacy with nothing to switch: the button is dimmed
            pose.pushPose();
            pose.translate(0.0F, 0.0F, 300.0F);
            sprite(g, BODY, 128, x, y, size, 0xFFFFFF, (ability == null ? 0.35F : 0.6F) * appear);
            pose.popPose();
        }
    }

    private static void drawHub(GuiGraphics g, Font font, LegacyData data, float appear) {
        sprite(g, HUB, 128, 0, 0, HUB_RADIUS * 2.0F, 0xFFFFFF, appear);
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(0.0F, 0.0F, 400.0F);
        if (hovered != null) {
            Ability ability = hovered.ability();
            pose.pushPose();
            pose.scale(1.6F, 1.6F, 1.0F);
            g.renderItem(new ItemStack(ability != null ? ability.icon : hovered.legacy().icon), -8, -8);
            pose.popPose();
        } else {
            int stamina = Math.round(data.stamina());
            int color = data.exhausted() ? 0xFF6060 : 0xBFE0FF;
            g.drawCenteredString(font, String.valueOf(stamina), 0, -6, alphaColor(color, appear));
            pose.pushPose();
            pose.scale(0.5F, 0.5F, 1.0F);
            g.drawCenteredString(font, Component.translatable("menu.lorienlegacies.stamina"), 0, 8, alphaColor(0x8090A8, appear));
            pose.popPose();
        }
        pose.popPose();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
    }

    /** Above the menu: what the pointer is on, whether it is on, what it does. */
    private static void drawCaption(GuiGraphics g, Font font, LegacyData data, Layout layout, float scale, float appear) {
        int x = g.guiWidth() / 2;
        int y = Math.max(2, (int) (g.guiHeight() / 2.0F - layout.extent() * scale - CAPTION_ROOM + 2.0F));
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(0.0F, 0.0F, 400.0F);
        if (layout.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("menu.lorienlegacies.none"), x, y + 11, alphaColor(0xC0C8D8, appear));
        } else if (data.exhausted()) {
            g.drawCenteredString(font, Component.translatable("menu.lorienlegacies.exhausted").withStyle(ChatFormatting.RED), x, y, alphaColor(0xFFFFFF, appear));
        } else if (hovered == null) {
            g.drawCenteredString(font, Component.translatable("menu.lorienlegacies.hint"), x, y, alphaColor(0x9AA4B8, appear));
        } else {
            Ability ability = hovered.ability();
            Component name = ability != null ? ability.displayName() : hovered.legacy().displayName();
            g.drawCenteredString(font, name.copy().withStyle(ChatFormatting.BOLD), x, y, alphaColor(hovered.legacy().color, appear));
            Component detail = ability == null
                    ? Component.translatable("legacy.lorienlegacies." + hovered.legacy().id + ".desc")
                    : Component.translatable("menu.lorienlegacies.state." + state(data, ability)).append(" · ").append(ability.description());
            g.drawCenteredString(font, detail, x, y + 11, alphaColor(0xC8D0DE, appear));
        }
        pose.popPose();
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

    /** A square texture centred on (x, y), {@code size} across, tinted and faded. */
    private static void sprite(GuiGraphics g, ResourceLocation texture, int textureSize, float x, float y, float size, int rgb, float alpha) {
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

    private static int alphaColor(int rgb, float alpha) {
        return (Math.max(4, (int) (alpha * 255.0F)) << 24) | (rgb & 0xFFFFFF);
    }

    private static float easeOut(float t) {
        float u = 1.0F - t;
        return 1.0F - u * u * u;
    }
}
