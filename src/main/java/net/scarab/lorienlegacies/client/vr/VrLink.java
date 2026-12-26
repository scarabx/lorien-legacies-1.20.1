package net.scarab.lorienlegacies.client.vr;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.LorienLegacies;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector2fc;
import org.joml.Vector3f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;

/**
 * What the mod asks of Vivecraft, and the only code that knows Vivecraft's names. All by name at run time
 * (reflection): the mod builds and runs without Vivecraft, and one jar works with every version of it.
 * {@link Api} is its official API (1.3.0 and later, the same on every Minecraft version, so a port keeps
 * it as it is); {@link Internals} is for the versions before that had one (1.0.0 to 1.2.5).
 * Anything that fails here turns VR support off and nothing else ({@link Vr}).
 */
interface VrLink {
    /** The headset is on and the game is being played in it. */
    boolean running() throws ReflectiveOperationException;

    /** The view being drawn now: LEFT, RIGHT, CENTER (your eyes), THIRD, CAMERA...; "VANILLA" when flat. */
    String pass() throws ReflectiveOperationException;

    @Nullable
    VrPose head() throws ReflectiveOperationException;

    @Nullable
    VrPose hand(InteractionHand hand) throws ReflectiveOperationException;

    /** How big you are in VR (Vivecraft's world scale): 1 normally. */
    float scale() throws ReflectiveOperationException;

    void buzz(InteractionHand hand, float seconds, float strength) throws ReflectiveOperationException;

    /**
     * Sets Vivecraft's own body in first person (its "show body" setting) and gives back what it was: Vivecraft then
     * draws your body in the headset, posed from the headset and controllers. False, and nothing done, on a
     * Vivecraft without that setting.
     */
    default boolean showBody(boolean on) {
        return Self.swap(on);
    }

    /**
     * The up and down of the stick Vivecraft turns you with (the right stick by default; it turns with left and right
     * only): -1 (pulled back) to 1 (pushed up). 0 when it cannot be read. Telekinesis's push and pull (piece 23).
     */
    default float turnStickY() {
        return Stick.y();
    }

    /** Vivecraft's turning stick, read through MCVR.getInputAction (the same in every version from 1.0). */
    final class Stick {
        private static final Logger LOGGER = LoggerFactory.getLogger(LorienLegacies.MOD_ID);
        @Nullable
        private static Method get, action, axis;
        @Nullable
        private static KeyMapping key;
        private static boolean sought, broken;

        private Stick() {
        }

        static float y() {
            if (broken) {
                return 0.0F;
            }
            try {
                if (!sought) {
                    sought = true;
                    Class<?> mcvr = Class.forName("org.vivecraft.client_vr.provider.MCVR");
                    get = mcvr.getMethod("get");
                    action = mcvr.getMethod("getInputAction", KeyMapping.class);
                    key = Arrays.stream(Minecraft.getInstance().options.keyMappings)
                            .filter(k -> k.getName().equals("vivecraft.key.rotateAxis")).findFirst().orElse(null);
                    if (key == null) {
                        throw new NoSuchFieldException("vivecraft.key.rotateAxis");
                    }
                }
                Object vr = get.invoke(null);
                Object input = vr == null ? null : action.invoke(vr, key);
                if (input == null) {
                    return 0.0F;
                }
                if (axis == null) {
                    axis = input.getClass().getMethod("getAxis2DUseTracked");
                }
                return axis.invoke(input) instanceof Vector2fc stick ? stick.y() : 0.0F;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                broken = true;
                LOGGER.warn("Vivecraft's turning stick cannot be read: Telekinesis's push and pull in VR is off", e);
                return 0.0F;
            }
        }
    }

    /** Vivecraft's "show body" setting, VRSettings.shouldRenderSelf (the same in every version from 1.0). */
    final class Self {
        private static final Logger LOGGER = LoggerFactory.getLogger(LorienLegacies.MOD_ID);
        @Nullable
        private static Object holder;
        @Nullable
        private static Field settings, renderSelf;
        private static boolean sought;

        private Self() {
        }

        static boolean swap(boolean on) {
            try {
                if (!sought) {
                    sought = true;
                    Class<?> holderClass = Class.forName("org.vivecraft.client_vr.ClientDataHolderVR");
                    holder = holderClass.getMethod("getInstance").invoke(null);
                    settings = holderClass.getField("vrSettings");
                    renderSelf = settings.getType().getField("shouldRenderSelf");
                }
                if (renderSelf == null) {
                    return false;
                }
                Object vrSettings = settings.get(holder);
                if (vrSettings == null) {
                    return false;
                }
                boolean was = renderSelf.getBoolean(vrSettings);
                renderSelf.setBoolean(vrSettings, on);
                return was;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                if (renderSelf != null || holder == null) {
                    LOGGER.warn("Vivecraft's \"show body\" setting is not where expected: your body is not drawn in VR", e);
                }
                renderSelf = null;
                return false;
            }
        }
    }

    static VrLink find() throws ReflectiveOperationException {
        try {
            Class.forName("org.vivecraft.api.client.VRClientAPI");
        } catch (ClassNotFoundException e) {
            return new Internals();
        }
        return new Api();
    }

    final class Api implements VrLink {
        private final Object client;
        private final Object rendering;
        private final Method running, worldPose, scale, buzz, flat, pass, handPosition;
        private final Method head, mainHand, offHand;
        private final Method position, rotation;
        private final Object mainHandPart, offHandPart;

        Api() throws ReflectiveOperationException {
            Class<?> clientApi = Class.forName("org.vivecraft.api.client.VRClientAPI");
            Class<?> renderingApi = Class.forName("org.vivecraft.api.client.VRRenderingAPI");
            Class<?> pose = Class.forName("org.vivecraft.api.data.VRPose");
            Class<?> part = Class.forName("org.vivecraft.api.data.VRBodyPartData");
            Class<?> partName = Class.forName("org.vivecraft.api.data.VRBodyPart");
            client = clientApi.getMethod("instance").invoke(null);
            rendering = renderingApi.getMethod("instance").invoke(null);
            running = clientApi.getMethod("isVRActive");
            worldPose = clientApi.getMethod("getWorldRenderPose");
            scale = clientApi.getMethod("getWorldScale");
            buzz = clientApi.getMethod("triggerHapticPulse", partName, float.class, float.class, float.class, float.class);
            flat = renderingApi.getMethod("isVanillaRenderPass");
            pass = renderingApi.getMethod("getCurrentRenderPass");
            handPosition = renderingApi.getMethod("getHandRenderPos", InteractionHand.class);
            head = pose.getMethod("getHead");
            mainHand = pose.getMethod("getMainHand");
            offHand = pose.getMethod("getOffHand");
            position = part.getMethod("getPos");
            rotation = part.getMethod("getRotation");
            mainHandPart = partName.getField("MAIN_HAND").get(null);
            offHandPart = partName.getField("OFF_HAND").get(null);
        }

        @Override
        public boolean running() throws ReflectiveOperationException {
            return (boolean) running.invoke(client);
        }

        @Override
        public String pass() throws ReflectiveOperationException {
            return (boolean) flat.invoke(rendering) ? "VANILLA" : String.valueOf(pass.invoke(rendering));
        }

        @Override
        public VrPose head() throws ReflectiveOperationException {
            Object pose = worldPose.invoke(client);
            if (pose == null) {
                return null;
            }
            Object part = head.invoke(pose);
            return pose(part, (Vec3) position.invoke(part));
        }

        @Override
        public VrPose hand(InteractionHand hand) throws ReflectiveOperationException {
            Object pose = worldPose.invoke(client);
            if (pose == null) {
                return null;
            }
            // where the hand is drawn (seated, Vivecraft draws it elsewhere than it is tracked)
            return pose((hand == InteractionHand.MAIN_HAND ? mainHand : offHand).invoke(pose), (Vec3) handPosition.invoke(rendering, hand));
        }

        private VrPose pose(Object part, Vec3 at) throws ReflectiveOperationException {
            Quaternionf turned = new Quaternionf((Quaternionfc) rotation.invoke(part));
            return VrPose.of(at, turned::transform);
        }

        @Override
        public float scale() throws ReflectiveOperationException {
            return (float) scale.invoke(client);
        }

        @Override
        public void buzz(InteractionHand hand, float seconds, float strength) throws ReflectiveOperationException {
            buzz.invoke(client, hand == InteractionHand.MAIN_HAND ? mainHandPart : offHandPart, seconds, 160.0F, strength, 0.0F);
        }
    }

    final class Internals implements VrLink {
        private final Object holder;
        private final Field running, player, currentPass, head, scale, device;
        private final Method flat, worldData, controller, position, vector;
        @Nullable
        private final Method handPosition;
        private final Method buzz;
        private final Object[] hands;

        Internals() throws ReflectiveOperationException {
            Class<?> state = Class.forName("org.vivecraft.client_vr.VRState");
            Class<?> holderClass = Class.forName("org.vivecraft.client_vr.ClientDataHolderVR");
            Class<?> data = Class.forName("org.vivecraft.client_vr.VRData");
            Class<?> pose = Class.forName("org.vivecraft.client_vr.VRData$VRDevicePose");
            Class<?> hand = Class.forName("org.vivecraft.client_vr.provider.ControllerType");
            holder = holderClass.getMethod("getInstance").invoke(null);
            running = Arrays.stream(state.getFields()).filter(f -> f.getName().equals("VR_RUNNING") || f.getName().equals("vrRunning"))
                    .findFirst().orElseThrow(() -> new NoSuchFieldException("VRState.vrRunning"));
            player = holderClass.getField("vrPlayer");
            currentPass = holderClass.getField("currentPass");
            device = holderClass.getField("vr");
            head = data.getField("hmd");
            scale = data.getField("worldScale");
            flat = Class.forName("org.vivecraft.client_xr.render_pass.RenderPassType").getMethod("isVanilla");
            worldData = player.getType().getMethod("getVRDataWorld");
            controller = data.getMethod("getController", int.class);
            position = pose.getMethod("getPosition");
            vector = method(pose, "getCustomVector"); // takes and returns a Vec3, or (1.2) joml's
            handPosition = handPosition();
            buzz = device.getType().getMethod("triggerHapticPulse", hand, float.class, float.class, float.class);
            hands = new Object[]{hand.getField("RIGHT").get(null), hand.getField("LEFT").get(null)};
        }

        /** Where a hand is drawn, which differs from where it is when seated; 1.0 had no such place. */
        @Nullable
        private static Method handPosition() throws NoSuchMethodException {
            try {
                return Class.forName("org.vivecraft.client_vr.render.helpers.RenderHelper").getMethod("getControllerRenderPos", int.class);
            } catch (ClassNotFoundException e) {
                return null;
            }
        }

        private static Method method(Class<?> owner, String name) throws NoSuchMethodException {
            return Arrays.stream(owner.getMethods()).filter(m -> m.getName().equals(name)).findFirst()
                    .orElseThrow(() -> new NoSuchMethodException(owner.getName() + "." + name));
        }

        @Override
        public boolean running() throws ReflectiveOperationException {
            return running.getBoolean(null);
        }

        @Override
        public String pass() throws ReflectiveOperationException {
            return (boolean) flat.invoke(null) ? "VANILLA" : String.valueOf(currentPass.get(holder));
        }

        @Nullable
        private Object world() throws ReflectiveOperationException {
            Object vrPlayer = player.get(holder);
            return vrPlayer == null ? null : worldData.invoke(vrPlayer);
        }

        @Override
        public VrPose head() throws ReflectiveOperationException {
            Object world = world();
            if (world == null) {
                return null;
            }
            Object pose = head.get(world);
            return pose(pose, (Vec3) position.invoke(pose));
        }

        @Override
        public VrPose hand(InteractionHand hand) throws ReflectiveOperationException {
            Object world = world();
            if (world == null) {
                return null;
            }
            Object pose = controller.invoke(world, hand.ordinal());
            return pose(pose, (Vec3) (handPosition == null ? position.invoke(pose) : handPosition.invoke(null, hand.ordinal())));
        }

        private VrPose pose(Object pose, Vec3 at) throws ReflectiveOperationException {
            return new VrPose(at, turned(pose, 0.0F, 0.0F, -1.0F), turned(pose, 0.0F, 1.0F, 0.0F));
        }

        private Vector3f turned(Object pose, float x, float y, float z) throws ReflectiveOperationException {
            Object axis = vector.getParameterTypes()[0] == Vec3.class ? new Vec3(x, y, z) : new Vector3f(x, y, z);
            Object turned = vector.invoke(pose, axis);
            return (turned instanceof Vec3 v ? v.toVector3f() : (Vector3f) turned).normalize();
        }

        @Override
        public float scale() throws ReflectiveOperationException {
            Object world = world();
            return world == null ? 1.0F : scale.getFloat(world);
        }

        @Override
        public void buzz(InteractionHand hand, float seconds, float strength) throws ReflectiveOperationException {
            buzz.invoke(device.get(holder), hands[hand.ordinal()], seconds, 160.0F, strength);
        }
    }
}
