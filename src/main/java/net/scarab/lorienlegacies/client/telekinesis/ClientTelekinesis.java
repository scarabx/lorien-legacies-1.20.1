package net.scarab.lorienlegacies.client.telekinesis;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.ability.Targeting;
import net.scarab.lorienlegacies.ability.Telekinesis;
import net.scarab.lorienlegacies.client.fire.HandFire;
import net.scarab.lorienlegacies.client.hand.HandEffects;
import net.scarab.lorienlegacies.client.radial.RadialMenu;
import net.scarab.lorienlegacies.client.vr.Vr;
import net.scarab.lorienlegacies.client.vr.VrPose;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.network.Packets;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Telekinesis on the client (piece 23): who holds what (Packets.Hold, for every player in view), your own right click,
 * the mouse's push and pull and the scroll wheel's lift (Packets.Steer), your view following what you hold, and the
 * hum. The haze is {@link Haze}, the outstretched hand {@link HoldHand}.
 * <p>
 * Flat: mouse forward pushes it away, back pulls it in (MouseHandlerMixin takes the mouse's up and down while you hold
 * something; left and right still turn you); the scroll wheel lifts and lowers it (InventoryMixin: the wheel changes no
 * hotbar slot then). VR: the turning stick's up and down pushes and pulls; the grips, which change the hotbar slot,
 * lift and lower it (they go through the same Inventory.swapPaint as the wheel).
 */
public final class ClientTelekinesis {
    /** One degree of mouse movement (as the view would turn) moves it this far: 2 cm of mouse at the usual speed is about 7 blocks. */
    private static final double BLOCKS_PER_DEGREE = 0.08;
    /** The VR stick at full tilt pushes this many blocks a tick; gentler tilts far less (squared). */
    private static final double VR_FULL_TILT = 2.0;
    private static final double VR_DEAD_ZONE = 0.15;
    /** How quickly your view turns up and down to keep what you hold in sight (per second). */
    private static final double FOLLOW_RATE = 8.0;
    private static final int FADE_IN_TICKS = 6;

    /** Held thing's id to its holder's, and back, in the client's level. */
    private static final Int2IntOpenHashMap HELD = new Int2IntOpenHashMap();
    private static final Int2IntOpenHashMap HOLDING = new Int2IntOpenHashMap();
    /** When each held thing was grabbed (client ticks), for the haze to fade in. */
    private static final Int2LongOpenHashMap SINCE = new Int2LongOpenHashMap();
    /** Each held thing's hum, by its id; and every hum still sounding, those fading out after a let-go too. */
    private static final Map<Integer, Hums> HUMS = new HashMap<>();
    private static final List<Hums> SOUNDING = new ArrayList<>();

    private static double push;
    private static double lift;
    private static long lastFrame;
    @Nullable
    private static ClientLevel level;
    private static long ticks;

    private ClientTelekinesis() {
    }

    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(Packets.Hold.TYPE, (packet, player, sender) -> hold(packet.holder(), packet.entity()));
        ClientPlayNetworking.registerGlobalReceiver(Packets.Deflected.TYPE, (packet, player, sender) ->
                Haze.ripple(new Vec3(packet.x(), packet.y(), packet.z())));
        CoreShaderRegistrationCallback.EVENT.register(Haze::registerShader);
        HandEffects.register(new HoldHand());
        ClientTickEvents.END_CLIENT_TICK.register(ClientTelekinesis::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
    }

    private static void clear() {
        HELD.clear();
        HOLDING.clear();
        SINCE.clear();
        SOUNDING.forEach(Hums::silence);
        SOUNDING.clear();
        HUMS.clear();
        Haze.clear();
        HoldHand.clear();
        push = 0.0;
        lift = 0.0;
    }

    private static void hold(int holder, int entity) {
        if (HOLDING.containsKey(holder)) {
            let(HOLDING.remove(holder));
        }
        if (entity < 0) {
            return;
        }
        if (HELD.containsKey(entity)) {
            HOLDING.remove(HELD.get(entity));
            let(entity);
        }
        HELD.put(entity, holder);
        HOLDING.put(holder, entity);
        SINCE.put(entity, ticks);
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getEntity(entity) != null) {
            boolean own = mc.player != null && holder == mc.player.getId();
            Hums hums = new Hums(entity, own);
            HUMS.put(entity, hums);
            SOUNDING.add(hums);
            mc.getSoundManager().play(hums.note);
            mc.getSoundManager().play(hums.swell);
        }
    }

    /** {@code entity} is no longer held: its haze fades and its hum dies away. */
    private static void let(int entity) {
        HELD.remove(entity);
        SINCE.remove(entity);
        Hums hums = HUMS.remove(entity);
        if (hums != null) {
            hums.end();
        }
        Minecraft mc = Minecraft.getInstance();
        Entity gone = mc.level == null ? null : mc.level.getEntity(entity);
        if (gone != null) {
            Haze.letGo(gone);
        }
    }

    // ================================================================== who holds what

    /** Is {@code entity} held by Telekinesis right now (client side: it does not fall between the server's moves). */
    public static boolean held(Entity entity) {
        return HELD.containsKey(entity.getId());
    }

    /** Every held thing's id with its holder's. */
    static Int2IntOpenHashMap pairs() {
        return HELD;
    }

    /** How far the haze has faded in, 0 to 1. */
    static float faded(int entity, float partial) {
        return Mth.clamp((ticks - SINCE.getOrDefault(entity, ticks) + partial) / FADE_IN_TICKS, 0.0F, 1.0F);
    }

    /** What your own player holds, if anything. */
    @Nullable
    public static Entity holding() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? null : heldBy(mc.player);
    }

    /** What {@code holder} holds, if anything. */
    @Nullable
    static Entity heldBy(Entity holder) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !HOLDING.containsKey(holder.getId())) {
            return null;
        }
        return mc.level.getEntity(HOLDING.get(holder.getId()));
    }

    /** The middle of {@code entity}, where the haze and the arm go to. */
    static Vec3 centre(Entity entity, float partial) {
        return entity.getPosition(partial).add(0.0, entity.getBbHeight() / 2.0, 0.0);
    }

    /** The shoulder of the arm {@code holder} uses, on their model. */
    static Vec3 shoulder(Entity holder, float partial) {
        boolean right = !(holder instanceof Player player) || player.getMainArm() == HumanoidArm.RIGHT;
        float yaw = (holder instanceof Player player ? Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot) : holder.getViewYRot(partial)) * Mth.DEG_TO_RAD;
        double side = right ? 0.3 : -0.3;
        return holder.getPosition(partial).add(-Mth.cos(yaw) * side, holder.getBbHeight() * 0.72, -Mth.sin(yaw) * side);
    }

    /**
     * Where the holder's power comes from: in VR your controller; flat in first person the palm of your outstretched
     * hand (HoldHand); anyone else (and you in third person) the hand of the arm they point at what they hold.
     */
    static Vec3 hand(Entity holder, float partial) {
        Minecraft mc = Minecraft.getInstance();
        boolean right = !(holder instanceof Player player) || player.getMainArm() == HumanoidArm.RIGHT;
        if (holder == mc.player) {
            VrPose pose = Vr.hand(InteractionHand.MAIN_HAND);
            if (pose != null) {
                return pose.position();
            }
            if (mc.options.getCameraType().isFirstPerson()) {
                Vector3f palm = HoldHand.palm();
                if (palm != null) {
                    return HandFire.toWorld(mc, palm);
                }
                Camera camera = mc.gameRenderer.getMainCamera();
                Vector3f look = camera.getLookVector();
                Vector3f up = camera.getUpVector();
                Vector3f left = camera.getLeftVector();
                float side = right ? -0.3F : 0.3F;
                return camera.getPosition().add(look.x * 0.55F - up.x * 0.28F + left.x * side, look.y * 0.55F - up.y * 0.28F + left.y * side,
                        look.z * 0.55F - up.z * 0.28F + left.z * side);
            }
        }
        Vec3 shoulder = shoulder(holder, partial);
        Entity held = heldBy(holder);
        float yaw = (holder instanceof Player player ? Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot) : holder.getViewYRot(partial)) * Mth.DEG_TO_RAD;
        Vec3 to = held != null ? centre(held, partial).subtract(shoulder) : new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
        return to.lengthSqr() < 1.0E-6 ? shoulder : shoulder.add(to.normalize().scale(HoldHand.ARM));
    }

    // ================================================================== your right click

    private static boolean grabChosen(LocalPlayer player) {
        return Legacies.active(player, Ability.TELEKINESIS_GRAB);
    }

    /** Sneak and right click, not on a block within reach (sneaking and placing a block is the game's own): Deflect. */
    public static boolean deflectPress(Minecraft mc) {
        return mc.player != null && grabChosen(mc.player) && mc.player.isShiftKeyDown()
                && !(mc.hitResult instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK);
    }

    /**
     * Telekinesis takes this right click (so the game's own use of it is skipped: MinecraftMixin): Deflect, a let-go, or
     * a grab of the thing aimed at. A right click at nothing grabbable is the game's own (eating, placing a block).
     */
    public static boolean takesRightClick(Minecraft mc) {
        if (mc.player == null || mc.screen != null || RadialMenu.isOpen() || !grabChosen(mc.player)) {
            return false;
        }
        return deflectPress(mc) || holding() != null || aimed(mc) != null;
    }

    /** Your right click for Telekinesis (ClientInput, once it is sure no left click joins it). */
    public static void rightPress(Minecraft mc) {
        if (mc.player == null || !grabChosen(mc.player)) {
            return;
        }
        if (deflectPress(mc)) {
            ClientPlayNetworking.send(new Packets.TelekinesisUse(Packets.TelekinesisUse.DEFLECT, -1));
        } else if (holding() != null) {
            ClientPlayNetworking.send(new Packets.TelekinesisUse(Packets.TelekinesisUse.RELEASE, -1));
        } else {
            Entity target = aimed(mc);
            if (target != null) {
                ClientPlayNetworking.send(new Packets.TelekinesisUse(Packets.TelekinesisUse.GRAB, target.getId()));
            }
        }
    }

    /** What a grab would take: along your view, or in VR along the controller, up to Telekinesis.GRAB_RANGE. */
    @Nullable
    public static Entity aimed(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null) {
            return null;
        }
        Vec3 eye;
        Vec3 look;
        VrPose pose = Vr.hand(InteractionHand.MAIN_HAND);
        if (pose != null) {
            eye = pose.position();
            look = new Vec3(pose.forward());
        } else {
            eye = player.getEyePosition(1.0F);
            look = player.getViewVector(1.0F);
        }
        Entity hit = Targeting.alongLine(player, eye, look, Telekinesis.GRAB_RANGE, 0.25, e -> {
            Entity root = Telekinesis.root(e);
            return root != player && Telekinesis.grabbable(root) && root != player.getRootVehicle();
        });
        return hit == null ? null : Telekinesis.root(hit);
    }

    // ================================================================== steering

    /**
     * For the autotest: how what you hold hums, {the steady note's loudness, the fuller layer's, the note's pitch, the
     * layer's, 1 if heard however far off}; null when you hold nothing.
     */
    @Nullable
    public static float[] hum() {
        Entity held = holding();
        Hums hums = held == null ? null : HUMS.get(held.getId());
        if (hums == null) {
            return null;
        }
        return new float[]{hums.loudness(false), hums.loudness(true), Hums.PITCH, Hums.PITCH, hums.own ? 1.0F : 0.0F};
    }

    /** You hold something and play flat: the mouse's up and down is the push and pull, not your view. */
    public static boolean takesMouse() {
        Minecraft mc = Minecraft.getInstance();
        return mc.screen == null && !Vr.active() && holding() != null;
    }

    /** MouseHandler.turnPlayer: the mouse moved {@code dy} (its own units) up or down while you hold something. */
    public static void mouse(double dy) {
        double s = Minecraft.getInstance().options.sensitivity().get() * 0.6 + 0.2;
        double degrees = dy * s * s * s * 8.0 * 0.15; // as far as it would have turned your view
        push -= degrees * BLOCKS_PER_DEGREE;           // forward (up the screen) is away from you
    }

    /** Inventory.swapPaint (the scroll wheel; in VR the grips): lifts or lowers what you hold. True when it took it. */
    public static boolean scroll(double direction) {
        if (holding() == null || direction == 0.0) {
            return false;
        }
        lift += Math.signum(direction);
        return true;
    }

    /**
     * Every frame while you hold something, flat: your view turns up or down to keep it in sight (the mouse's up and
     * down moves it now, so it would soon be out of view).
     */
    public static void followPitch(Minecraft mc) {
        long now = System.nanoTime();
        double seconds = Math.min(0.1, (now - lastFrame) / 1.0E9);
        lastFrame = now;
        Entity held = holding();
        if (held == null || mc.player == null || !takesMouse()) {
            return;
        }
        float partial = mc.getFrameTime();
        Vec3 eye = mc.player.getEyePosition(partial);
        Vec3 to = centre(held, partial).subtract(eye);
        float pitch = (float) (-Mth.atan2(to.y, Math.max(0.5, to.horizontalDistance())) * Mth.RAD_TO_DEG);
        float k = (float) (1.0 - Math.exp(-FOLLOW_RATE * seconds));
        float turn = (pitch - mc.player.getXRot()) * k;
        mc.player.turn(0.0, turn / 0.15);
    }

    private static void tick(Minecraft mc) {
        ticks++;
        if (mc.level != level) {
            level = mc.level;
            clear();
        }
        HoldHand.tick(mc);
        SOUNDING.removeIf(Hums::tick);
        if (holding() == null) {
            push = 0.0;
            lift = 0.0;
            return;
        }
        if (Vr.active()) {
            float y = Vr.turnStickY();
            if (Math.abs(y) > VR_DEAD_ZONE) {
                double tilt = (Math.abs(y) - VR_DEAD_ZONE) / (1.0 - VR_DEAD_ZONE);
                push += Math.signum(y) * tilt * tilt * VR_FULL_TILT;
            }
        }
        if (push != 0.0 || lift != 0.0) {
            ClientPlayNetworking.send(new Packets.Steer((float) push, (float) lift));
            push = 0.0;
            lift = 0.0;
        }
    }

    // ================================================================== the hum

    /**
     * The hum of one hold, at the held thing: one steady note, quiet but there (the user, 26 Dec 2026: "subtle but
     * hearable"). Moved faster it never rises in pitch (that sounded like "a motorbike revving"): it hums harder, a fuller
     * layer of the same note (telekinesis.hum_swell) swelling in under it, and a little louder, rising and settling
     * gently. Your own hold is heard however far off the held thing is (it does not fade with distance, though it still
     * comes from where the thing is); anyone else's fades as sounds do.
     * <p>
     * Kept here, ticked with the client, and only read by its two loops: the sound engine ticks a sound only while it
     * plays it.
     */
    private static final class Hums {
        /** The steady note's loudness, and how much louder it is at full speed; the fuller layer's at full speed. */
        private static final float NOTE = 0.5F;
        private static final float NOTE_FAST = 0.15F;
        private static final float SWELL = 0.85F;
        /** Both loops, always: the same note. */
        static final float PITCH = 1.0F;
        /** Blocks a tick at which it hums hardest. */
        private static final float FULL_SPEED = 1.2F;
        /** Each tick the hum takes up this share of how fast the held thing moves now: gentle, no throttle blips. */
        private static final float FOLLOW = 0.2F;

        final int entity;
        final boolean own;
        final Hum note;
        final Hum swell;
        /** How far it has faded in (to 1), or out (to 0) once let go. */
        float fade = 0.2F;
        boolean ending;
        float speed;

        Hums(int entity, boolean own) {
            this.entity = entity;
            this.own = own;
            this.note = new Hum(this, false);
            this.swell = new Hum(this, true);
        }

        void end() {
            ending = true;
        }

        /** Gone at once (the level changed). */
        void silence() {
            fade = 0.0F;
        }

        /** Every client tick: fades in or out and follows the held thing's speed. True once it has faded out. */
        boolean tick() {
            Minecraft mc = Minecraft.getInstance();
            Entity held = mc.level == null ? null : mc.level.getEntity(entity);
            fade = ending || held == null ? fade - 0.2F : Math.min(1.0F, fade + 0.25F);
            if (held != null) {
                Vec3 moved = held.position().subtract(held.xo, held.yo, held.zo);
                speed += ((float) moved.length() - speed) * FOLLOW;
            }
            return fade <= 0.0F;
        }

        /** How loud the steady note is now, or with {@code swell} the fuller layer. */
        float loudness(boolean swell) {
            float fast = Mth.clamp(speed / FULL_SPEED, 0.0F, 1.0F);
            float loud = swell ? SWELL * fast * fast * (3.0F - 2.0F * fast) : NOTE + NOTE_FAST * fast;
            return loud * Math.max(fade, 0.0F);
        }
    }

    /** One loop of a hum: it sounds where the held thing is, as loud as its {@link Hums} says. */
    private static final class Hum extends AbstractTickableSoundInstance {
        private final Hums hums;
        private final boolean swell;

        Hum(Hums hums, boolean swell) {
            super(swell ? ModContent.TELEKINESIS_HUM_SWELL : ModContent.TELEKINESIS_HUM, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.hums = hums;
            this.swell = swell;
            this.looping = true;
            this.delay = 0;
            this.attenuation = hums.own ? SoundInstance.Attenuation.NONE : SoundInstance.Attenuation.LINEAR;
            this.pitch = Hums.PITCH;
            place();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            if (hums.fade <= 0.0F) {
                stop();
                return;
            }
            place();
        }

        private void place() {
            Minecraft mc = Minecraft.getInstance();
            Entity held = mc.level == null ? null : mc.level.getEntity(hums.entity);
            if (held != null) {
                x = held.getX();
                y = held.getY() + held.getBbHeight() / 2.0;
                z = held.getZ();
            }
            volume = hums.loudness(swell);
        }
    }
}
