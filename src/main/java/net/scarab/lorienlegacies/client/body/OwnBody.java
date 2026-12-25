package net.scarab.lorienlegacies.client.body;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.scarab.lorienlegacies.client.vr.Vr;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Your own body, seen in first person (piece 21): looking down you see your chest, legs and feet as you would, on a
 * flat screen, at all times; a key turns it off and on, remembered between games. The camera stays at the eyes. The
 * body is drawn a little behind the eye, as a real neck is behind the eyes, without its head (and what is worn on
 * it). Looking ahead your arms are the game's first-person hands, so all that is shown on the hands (a
 * {@code HandEffect}: the burning hand, the fireball on it; items; swinging) is as it is without the body. Looking
 * down the first-person hands slide away and the body's own arms are drawn, hanging at your sides with what they
 * hold and what burns on them (the user: "arms are gone/invisible/cut off"). In VR the mod does not draw it:
 * it has Vivecraft draw your body (Vivecraft's own "show body", posed from the headset and controllers) whenever the
 * world is drawn, and gives Vivecraft's setting back after; the same key turns that off.
 * <p>
 * <b>The hook for every ability:</b> something an ability shows on the hands is a {@code HandEffect}. Something it
 * shows on the body is a model layer; if it should show on your own first-person body too it implements
 * {@link Shown} and, while {@link #drawing()}, leaves out the head, and the arms unless {@link #armsShown()}.
 * Every other layer is left off your
 * own first-person body (the game's held items and head items, stuck arrows, parrots, other mods' layers, the
 * burning hand's model layer), so nothing is drawn twice or round the camera.
 */
public final class OwnBody {
    private static final Logger LOG = LoggerFactory.getLogger("lorienlegacies");
    private static final String FILE_NAME = "lorienlegacies-client.properties";
    private static final String KEY = "firstPersonBody";
    /** How far behind the eye the body is drawn (blocks): standing, and crouching (the crouched body leans forward). */
    public static final float BACK = 0.12F;
    /** ...more crouching (the crouched body bends forward, towards the eye). */
    public static final float BACK_CROUCHING = 0.25F;
    /** ...and up to this much more looking straight down, so you see your legs and feet, not the tops of your shoulders. */
    public static final float BACK_LOOKING_DOWN = 0.2F;
    /** How far the body may turn from the way you look, standing still (the game lets it lag up to 75 degrees). */
    private static final float MAX_TWIST = 20.0F;
    private static float bodyYaw, bodyYawO;
    /**
     * The body's height in first person, about the feet: the game's eye is only 0.12 blocks above the shoulders (a
     * real one is twice that), which put the shoulders and arms right at the camera, looming over the view.
     */
    public static final float HEIGHT = 0.88F;
    /** Looking further down than this (degrees) the body's own arms are drawn... */
    public static final float ARMS_PITCH = 55.0F;
    /** ...while the first-person hands slide down out of the view, from the first pitch to the second. */
    private static final float HANDS_AWAY_FROM = 40.0F, HANDS_AWAY_TO = 60.0F;
    private static boolean arms;
    private static int armsDrawn;
    private static int drawn;

    /** A body layer that also shows on your own body in first person (it leaves out the head and arms there). */
    public interface Shown {
    }

    private static boolean enabled = true;
    /** The world is being drawn now, with your own body in it (LevelRenderer.renderLevel). */
    private static boolean inLevel;
    /** Your own body is being drawn now (PlayerRenderer.render). */
    private static boolean drawing;
    private static double movedX, movedZ;

    private OwnBody() {
    }

    // ================================================================== the setting

    public static boolean enabled() {
        return enabled;
    }

    /** The key: off if on, on if off; says so above the hotbar and remembers it. */
    public static void toggle(Minecraft mc) {
        setEnabled(!enabled);
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.translatable(
                    enabled ? "message.lorienlegacies.first_person_body.on" : "message.lorienlegacies.first_person_body.off"), true);
        }
    }

    public static void setEnabled(boolean on) {
        enabled = on;
        save();
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
    }

    /** At start-up: reads the setting (on if there is none yet). */
    public static void load() {
        Path file = file();
        if (!Files.exists(file)) {
            return;
        }
        Properties values = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            values.load(reader);
            enabled = !"false".equalsIgnoreCase(values.getProperty(KEY, "true").trim());
        } catch (IOException e) {
            LOG.warn("Lorien Legacies: could not read {}", file, e);
        }
    }

    private static void save() {
        Path file = file();
        Properties values = new Properties();
        values.setProperty(KEY, Boolean.toString(enabled));
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                values.store(writer, "Lorien Legacies, this computer only. firstPersonBody: your own body seen in first person");
            }
        } catch (IOException e) {
            LOG.warn("Lorien Legacies: could not write {}", file, e);
        }
    }

    // ================================================================== when

    /** Your own body is to be seen now: turned on, a flat screen, first person, standing or crouching. */
    public static boolean shown() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (!enabled || player == null || Vr.active() || mc.getCameraEntity() != player || !mc.options.getCameraType().isFirstPerson()) {
            return false;
        }
        if (player.isSpectator() || player.isSleeping() || player.isFallFlying() || player.isAutoSpinAttack()) {
            return false;   // lying flat, the body would be drawn round the camera
        }
        Pose pose = player.getPose();
        return pose == Pose.STANDING || pose == Pose.CROUCHING;
    }

    /** In VR: Vivecraft is drawing your body for the mod now, and its own "show body" setting to give back after. */
    private static boolean vrShowing, vrHad;
    /** The world is being drawn for a VR eye now. */
    private static boolean vrEye;
    private static int vrDrawn;

    /**
     * In VR, your own body is drawn (by Vivecraft, asked by the mod): the setting is on and you are not a spectator.
     * Vivecraft itself leaves it out while you sleep.
     */
    public static boolean shownInVr() {
        LocalPlayer player = Minecraft.getInstance().player;
        return enabled && player != null && !player.isSpectator() && Vr.active();
    }

    /** LevelRenderer.renderLevel, at its start and end: the world drawn now has your own body in it, or not. */
    public static void beginLevel() {
        inLevel = shown();
        vrEye = Vr.ownEyes();
        if (shownInVr()) {
            boolean had = Vr.showBody(true);
            if (!vrShowing) {   // (if an end was ever missed, the setting read now is the mod's own, not the player's)
                vrHad = had;
                vrShowing = true;
            }
        }
    }

    public static void endLevel() {
        inLevel = false;
        vrEye = false;
        if (vrShowing) {
            Vr.showBody(vrHad);
            vrShowing = false;
        }
    }

    /** The world is being drawn for one of your eyes in VR now (LevelRenderer.renderLevel). */
    public static boolean inVrEye() {
        return vrEye;
    }

    /** How many times your own body has been drawn in a VR eye (for the tests). */
    public static int vrDrawnCount() {
        return vrDrawn;
    }

    /** The world is being drawn with your own body in it (the camera counts as detached for drawing it). */
    public static boolean inLevel() {
        return inLevel;
    }

    /** This entity is your own body, drawn in first person now. */
    public static boolean isOwn(Entity entity) {
        return inLevel && entity == Minecraft.getInstance().player;
    }

    /** Your own body is being drawn now: layers and models leave out the head, and the arms unless {@link #armsShown()}. */
    public static boolean drawing() {
        return drawing;
    }

    /** While your own body is drawn: you look down far enough that its own arms are drawn (the first-person hands are away). */
    public static boolean armsShown() {
        return drawing && arms;
    }

    /**
     * How far the first-person hands have slid away (0 there, 1 gone): looking down, the body's own arms take over.
     * 0 whenever your own body is not seen.
     */
    public static float handsAway(float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (!shown()) {
            return 0.0F;
        }
        float pitch = Mth.lerp(partial, mc.player.xRotO, mc.player.getXRot());
        float k = Mth.clamp((pitch - HANDS_AWAY_FROM) / (HANDS_AWAY_TO - HANDS_AWAY_FROM), 0.0F, 1.0F);
        return k * k * (3.0F - 2.0F * k);
    }

    // ================================================================== drawing

    /** PlayerRenderer.render, at its start: for your own body, moves it behind the eye. */
    public static void begin(AbstractClientPlayer player, float partial, PoseStack poseStack) {
        if (player == Minecraft.getInstance().player && Vr.ownEyes()) {
            vrDrawn++;   // Vivecraft draws and poses it
        }
        drawing = isOwn(player);
        if (!drawing) {
            return;
        }
        float pitch = Mth.lerp(partial, player.xRotO, player.getXRot());
        arms = pitch >= ARMS_PITCH;
        float back = (player.isCrouching() ? BACK_CROUCHING : BACK) + BACK_LOOKING_DOWN * Mth.clamp((pitch - 60.0F) / 30.0F, 0.0F, 1.0F);
        // the body turned no further than MAX_TWIST from the view: twisted further it looks lying askew under you
        bodyYaw = player.yBodyRot;
        bodyYawO = player.yBodyRotO;
        player.yBodyRot = player.getYRot() + Mth.clamp(Mth.wrapDegrees(player.yBodyRot - player.getYRot()), -MAX_TWIST, MAX_TWIST);
        player.yBodyRotO = player.yRotO + Mth.clamp(Mth.wrapDegrees(player.yBodyRotO - player.yRotO), -MAX_TWIST, MAX_TWIST);
        // behind the eye along the way you look (the body itself still turns as it does), so it stays under the view
        float lookYaw = (float) Math.toRadians(Mth.rotLerp(partial, player.yRotO, player.getYRot()));
        // facing (-sin, 0, cos): behind is (sin, 0, -cos)
        movedX = Mth.sin(lookYaw) * back;
        movedZ = -Mth.cos(lookYaw) * back;
        poseStack.translate(movedX, 0.0, movedZ);
        poseStack.pushPose();
        poseStack.scale(1.0F, HEIGHT, 1.0F);   // about the feet: they stay on the ground
    }

    /** PlayerRenderer.render, at its end: back where it was (the game's shadow is drawn after it). */
    public static void end(PoseStack poseStack) {
        if (drawing) {
            poseStack.popPose();
            poseStack.translate(-movedX, 0.0, -movedZ);
            Player player = Minecraft.getInstance().player;
            if (player != null) {
                player.yBodyRot = bodyYaw;
                player.yBodyRotO = bodyYawO;
            }
            drawing = false;
        }
    }

    /** How many times your own body has been drawn in first person (for the tests). */
    public static int drawnCount() {
        return drawn;
    }

    /** How many times your own body has been drawn with its arms (for the tests). */
    public static int armsDrawnCount() {
        return armsDrawn;
    }

    /** No head; no arms unless you look down far enough (otherwise the first-person hands are the arms). */
    public static void hideParts(HumanoidModel<?> model) {
        if (model instanceof PlayerModel<?>) {
            drawn++;
            if (arms) {
                armsDrawn++;
            }
        }
        model.head.visible = false;
        model.hat.visible = false;
        if (arms) {
            return;
        }
        model.rightArm.visible = false;
        model.leftArm.visible = false;
        if (model instanceof PlayerModel<?> player) {
            player.rightSleeve.visible = false;
            player.leftSleeve.visible = false;
        }
    }

    /**
     * This layer is drawn on your own first-person body: the armour (no helmet), cape, elytra and {@link Shown}; with
     * the body's own arms drawn, also what they hold.
     */
    public static boolean keeps(RenderLayer<?, ?> layer) {
        return layer instanceof Shown || layer instanceof HumanoidArmorLayer<?, ?, ?> || layer instanceof CapeLayer
                || layer instanceof ElytraLayer<?, ?> || (arms && layer instanceof ItemInHandLayer<?, ?>);
    }
}
