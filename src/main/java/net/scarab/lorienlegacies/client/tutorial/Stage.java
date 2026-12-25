package net.scarab.lorienlegacies.client.tutorial;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EvokerFangsModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.scarab.lorienlegacies.LorienLegacies;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.scarab.lorienlegacies.client.StaminaBarTexture;
import net.scarab.lorienlegacies.client.fire.FireRender;
import net.scarab.lorienlegacies.client.fire.Flames;
import net.scarab.lorienlegacies.client.fire.BodyFire;
import net.scarab.lorienlegacies.client.fire.HandFire;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.legacy.Legacy;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * What a tutorial scene is made of, in the scene's own space: one unit is a block at full size (the hologram draws
 * it at {@link Hologram#SCALE}), the floor's top at y 0, x to the viewer's right, z towards the viewer. Blocks
 * (props), a pool of lava, the figure (a player in your skin) and mobs (actors), and the hologram's own fire, ash,
 * hearts and glows. Scenes move things each tick; the stage animates them (walking, hurt flashes, burning to ash)
 * and draws them.
 */
public final class Stage {
    private static final RandomSource RANDOM = RandomSource.create();
    private static final ResourceLocation HEARTS = new ResourceLocation("textures/gui/icons.png");
    private static final ResourceLocation DISC = new ResourceLocation("lorienlegacies", "textures/gui/radial/glow.png");
    /** The fireball's radius at its first size (HandFire's BALL_RADIUS). */
    private static final float BALL_RADIUS = 0.15F / Hologram.SCALE;
    /** A block burning to ash first darkens and burns this long before it crumbles (ticks). */
    private static final int ASH_DARKEN = 14;

    private static final ResourceLocation ICICLES = new ResourceLocation(LorienLegacies.MOD_ID, "textures/entity/icicles.png");
    final Legacy legacy;
    final ClientLevel level;
    private final List<Prop> props = new ArrayList<>();
    private final List<float[]> lava = new ArrayList<>();
    private final List<float[]> water = new ArrayList<>();
    private final List<float[]> ice = new ArrayList<>();
    private final List<Thing> things = new ArrayList<>();
    private final List<int[]> icicles = new ArrayList<>();
    @Nullable
    private EvokerFangsModel<Entity> iciclesModel;
    private final List<Actor> actors = new ArrayList<>();
    private final List<Bit> bits = new ArrayList<>();
    private final List<Ball> balls = new ArrayList<>();
    private Actor figure;
    int time;

    // the figure's hearts over its head (health 0 to 20), and the glows of the legacy
    float health = 20.0F;
    private float healthShown = 20.0F;
    private float healthShownO = 20.0F;
    boolean heartsOn;
    private float hearts;
    private float heartsO;
    /** The legacy's glow gathering round the figure (0 to 1), a pale pulse (a close call that gave nothing), the burst. */
    float aura;
    private float auraShown;
    private float auraShownO;
    private int stirAt = -1000;
    private float stirStrength;
    private int burstAt = -1000;
    /** Whose burst it is: the scene's legacy, or one learned by watching (Ximic). */
    private Legacy burstLegacy;
    /** The light on the stage: {@code dark} 0 (lit) to 1 (pitch dark), {@code nightSight} 0 to 1 (Noxen's pale sight). */
    float dark;
    private float darkShown;
    private float darkShownO;
    float nightSight;
    private float sightShown;
    private float sightShownO;
    /** The hearts frozen, as in powder snow. */
    boolean frozenHearts;
    /** Rain falling over the stage. */
    boolean raining;
    /** Legacies shining in a row over the figure (Ximic: the five you have). */
    final List<Legacy> owned = new ArrayList<>();
    private final List<Bolt> bolts = new ArrayList<>();
    private final List<Thrown> thrown = new ArrayList<>();
    private int flashAt = -1000;
    /** A clock over the figure counting down (seconds left; below 0, none), and the stamina bar (0 to 1; below 0, none). */
    float clock = -1.0F;
    float stamina = -1.0F;
    private float staminaO = -1.0F;
    /** Pictures over the figure: an ability chosen on the menu. */
    private final List<Picture> pictures = new ArrayList<>();
    private final List<int[]> blasts = new ArrayList<>();

    Stage(Legacy legacy, ClientLevel level) {
        this.legacy = legacy;
        this.level = level;
        this.burstLegacy = legacy;
    }

    // ================================================================== building the scene

    /** A block at (x, y, z), its lower corner there. */
    Prop block(BlockState state, float x, float y, float z) {
        Prop prop = new Prop(state, x, y, z);
        props.add(prop);
        return prop;
    }

    /** A row of blocks along x, from x0 for n blocks, at (y, z), all the same. */
    void row(BlockState state, float x0, int n, float y, float z) {
        for (int i = 0; i < n; i++) {
            block(state, x0 + i, y, z);
        }
    }

    /** A block of lava whose cell starts at (x, y, z): its surface just under the top of the cell. */
    void lava(float x, float y, float z) {
        lava.add(new float[]{x, y, z});
    }

    /** A block of water whose cell starts at (x, y, z), drawn see-through; its top just under the top of the cell. */
    void water(float x, float y, float z) {
        water.add(new float[]{x, y, z});
    }

    /** The water at (x, y, z) freezes into ice (Freeze Water), drawn see-through as the game's ice is. */
    void freeze(float x, float y, float z) {
        if (water.removeIf(cell -> cell[0] == x && cell[1] == y && cell[2] == z)) {
            ice.add(new float[]{x, y, z});
            snow(x + 0.5F, y + 1.0F, z + 0.5F, 1.0F, 4);
        }
    }

    boolean frozen(float x, float y, float z) {
        return has(ice, x, y, z);
    }

    /** Something that is not alive (an arrow, an item on the ground), drawn by the game as it is. */
    Thing thing(Entity entity, float x, float y, float z) {
        Thing thing = new Thing(entity, x, y, z);
        things.add(thing);
        return thing;
    }

    /** Glacen's icicles rising under (x, z) and going down again, as the game draws them. */
    void icicles(float x, float z) {
        icicles.add(new int[]{time, Float.floatToIntBits(x), Float.floatToIntBits(z)});
        snow(x, 0.3F, z, 1.0F, 6);
    }

    /** The figure: a player in your own skin. */
    Actor figure(float x, float y, float z, float yaw) {
        figure = new Actor(new Figure(level), x, y, z, yaw);
        actors.add(figure);
        return figure;
    }

    Actor figure() {
        return figure;
    }

    /** A mob, standing still where it is put. */
    Actor mob(EntityType<? extends LivingEntity> type, float x, float y, float z, float yaw) {
        LivingEntity entity = type.create(level);
        Actor actor = new Actor(entity, x, y, z, yaw);
        actors.add(actor);
        return actor;
    }

    // ================================================================== what happens

    /**
     * The legacy stirs (piece 16): a close call that gave nothing yet. Its picture glows faintly over the figure, in
     * its colour, swelling with a heartbeat, as it does in front of your eyes in the game; {@code strength} 0 to 1.
     */
    void stir(float strength) {
        stirAt = time;
        stirStrength = strength;
    }

    /** How long a stirring shows (ticks), and when its beats come. */
    static final int STIR_TICKS = 50;
    private static final int STIR_BEAT_GAP = 14;

    /** The stirring's swell, up at each beat (one beat for each third of its strength) and dying away. */
    private float stirPulse(float t) {
        float p = 0.0F;
        int beats = Math.max(1, Math.round(stirStrength * 3.0F));
        for (int i = 0; i < beats; i++) {
            float since = t - stirAt - 2 - i * STIR_BEAT_GAP;
            if (since >= 0.0F) {
                p += (float) Math.exp(-since / 4.0F);
            }
        }
        return Math.min(p, 1.5F);
    }

    /** The legacy wakes: a burst of its colour round the figure, sparks, its picture rising over it. */
    void burst() {
        burstAt = time;
        Vector3f c = figure.centre();
        int rgb = burstLegacy.color;
        for (int i = 0; i < 40; i++) {
            Bit spark = new Bit(Bit.SPARK, c.x, c.y, c.z);
            float a = RANDOM.nextFloat() * Mth.TWO_PI;
            float up = RANDOM.nextFloat() * 0.18F - 0.02F;
            float out = 0.08F + RANDOM.nextFloat() * 0.12F;
            spark.vx = Mth.cos(a) * out;
            spark.vz = Mth.sin(a) * out;
            spark.vy = up;
            spark.life = 18 + RANDOM.nextInt(18);
            spark.size = 0.18F + RANDOM.nextFloat() * 0.14F;
            spark.r = ((rgb >> 16) & 255) / 255.0F;
            spark.g = ((rgb >> 8) & 255) / 255.0F;
            spark.b = (rgb & 255) / 255.0F;
            bits.add(spark);
        }
    }

    /** Another legacy wakes (Ximic learning one by watching): its burst and its picture rising. */
    void burst(Legacy which) {
        burstLegacy = which;
        burst();
    }

    /** Bubbles rising from a spot (under water). */
    void bubbles(float x, float y, float z, int count) {
        for (int i = 0; i < count; i++) {
            Bit bubble = new Bit(Bit.BUBBLE, x + (RANDOM.nextFloat() - 0.5F) * 0.5F, y, z + (RANDOM.nextFloat() - 0.5F) * 0.5F);
            bubble.vy = 0.05F + RANDOM.nextFloat() * 0.04F;
            bubble.life = 14 + RANDOM.nextInt(10);
            bubble.size = 0.12F + RANDOM.nextFloat() * 0.1F;
            bits.add(bubble);
        }
    }

    /** Snowflakes and frost drifting round a spot. */
    void snow(float x, float y, float z, float spread, int count) {
        for (int i = 0; i < count; i++) {
            Bit flake = new Bit(Bit.SNOW, x + (RANDOM.nextFloat() - 0.5F) * spread, y + RANDOM.nextFloat() * spread * 0.6F,
                    z + (RANDOM.nextFloat() - 0.5F) * spread);
            flake.vy = -0.01F - RANDOM.nextFloat() * 0.015F;
            flake.vx = (RANDOM.nextFloat() - 0.5F) * 0.02F;
            flake.life = 20 + RANDOM.nextInt(20);
            flake.size = 0.09F + RANDOM.nextFloat() * 0.07F;
            bits.add(flake);
        }
    }

    /** Puffs of dust ({@code rgb}) over a box: sand dug out, a block crumbling. */
    void dust(float x0, float y0, float z0, float x1, float y1, float z1, int rgb, int count) {
        for (int i = 0; i < count; i++) {
            Bit puff = new Bit(Bit.DUST, Mth.lerp(RANDOM.nextFloat(), x0, x1), Mth.lerp(RANDOM.nextFloat(), y0, y1), Mth.lerp(RANDOM.nextFloat(), z0, z1));
            puff.vy = 0.01F;
            puff.vx = (RANDOM.nextFloat() - 0.5F) * 0.04F;
            puff.vz = (RANDOM.nextFloat() - 0.5F) * 0.04F;
            puff.life = 18 + RANDOM.nextInt(14);
            puff.size = 0.6F + RANDOM.nextFloat() * 0.4F;
            puff.r = ((rgb >> 16) & 255) / 255.0F;
            puff.g = ((rgb >> 8) & 255) / 255.0F;
            puff.b = (rgb & 255) / 255.0F;
            bits.add(puff);
        }
    }

    /** Small sparks of {@code rgb} bursting from a spot: something vanishing, or appearing. */
    void sparkle(float x, float y, float z, int rgb, int count) {
        for (int i = 0; i < count; i++) {
            Bit spark = new Bit(Bit.SPARK, x + (RANDOM.nextFloat() - 0.5F) * 0.6F, y + RANDOM.nextFloat() * 1.6F,
                    z + (RANDOM.nextFloat() - 0.5F) * 0.6F);
            float a = RANDOM.nextFloat() * Mth.TWO_PI;
            spark.vx = Mth.cos(a) * 0.04F;
            spark.vz = Mth.sin(a) * 0.04F;
            spark.vy = 0.02F + RANDOM.nextFloat() * 0.03F;
            spark.life = 10 + RANDOM.nextInt(10);
            spark.size = 0.16F + RANDOM.nextFloat() * 0.1F;
            spark.r = ((rgb >> 16) & 255) / 255.0F;
            spark.g = ((rgb >> 8) & 255) / 255.0F;
            spark.b = (rgb & 255) / 255.0F;
            bits.add(spark);
        }
    }

    /** A glowing trail left where an actor is now (Accelix's speed). */
    void streak(Actor actor, int rgb) {
        Vector3f c = actor.centre();
        for (int i = 0; i < 3; i++) {
            Bit trail = new Bit(Bit.SPARK, c.x, c.y - 0.5F + i * 0.45F, c.z);
            trail.life = 8;
            trail.size = 0.55F;
            trail.r = ((rgb >> 16) & 255) / 255.0F * 0.7F;
            trail.g = ((rgb >> 8) & 255) / 255.0F * 0.7F;
            trail.b = (rgb & 255) / 255.0F * 0.7F;
            bits.add(trail);
        }
    }

    /** Something blows up at (x, y, z), as a creeper does: a white flash, grey smoke and flying bits of earth. */
    void explode(float x, float y, float z) {
        blasts.add(new int[]{time, Float.floatToIntBits(x), Float.floatToIntBits(y), Float.floatToIntBits(z), 1});
        for (int i = 0; i < 12; i++) {
            Bit puff = new Bit(Bit.ASH, x + (RANDOM.nextFloat() - 0.5F) * 1.8F, y + RANDOM.nextFloat() * 1.4F, z + (RANDOM.nextFloat() - 0.5F) * 1.8F);
            puff.vx = (RANDOM.nextFloat() - 0.5F) * 0.08F;
            puff.vy = 0.02F + RANDOM.nextFloat() * 0.04F;
            puff.vz = (RANDOM.nextFloat() - 0.5F) * 0.08F;
            puff.life = 20 + RANDOM.nextInt(20);
            puff.size = 1.0F + RANDOM.nextFloat() * 0.8F;
            bits.add(puff);
        }
        for (int i = 0; i < 24; i++) {
            Bit clod = new Bit(Bit.FLAKE, x + (RANDOM.nextFloat() - 0.5F) * 0.6F, y + 0.3F, z + (RANDOM.nextFloat() - 0.5F) * 0.6F);
            clod.vx = (RANDOM.nextFloat() - 0.5F) * 0.3F;
            clod.vz = (RANDOM.nextFloat() - 0.5F) * 0.3F;
            clod.vy = 0.1F + RANDOM.nextFloat() * 0.2F;
            clod.fall = true;
            clod.life = 30 + RANDOM.nextInt(20);
            clod.size = 0.1F + RANDOM.nextFloat() * 0.08F;
            clod.col = Flames.FLAKE + RANDOM.nextInt(Flames.FLAKES);
            bits.add(clod);
        }
    }

    /** A small block thrown from {@code actor}'s hand to {@code to}, in an arc, landing after {@code ticks}. */
    void throwBlock(BlockState state, Actor actor, Vector3f to, int ticks) {
        actor.swing();
        Vector3f from = actor.centre().add(0.0F, 0.5F, 0.0F);
        thrown.add(new Thrown(state, ItemStack.EMPTY, from, to, time, ticks, 0.8F));
    }

    /** An item thrown from {@code actor}'s hand to {@code to} (an iceball, a charged block), arcing {@code arc} high. */
    void throwItem(ItemStack stack, Actor actor, Vector3f to, int ticks, float arc) {
        actor.swing();
        Vector3f from = actor.centre().add(0.0F, 0.5F, 0.0F);
        thrown.add(new Thrown(null, stack, from, to, time, ticks, arc));
    }

    /** A ring of sparks of {@code rgb} spreading out from (x, y, z) to {@code radius} (Push), or in to it (Pull). */
    void ring(float x, float y, float z, float radius, int rgb, boolean in) {
        for (int i = 0; i < 28; i++) {
            float a = i / 28.0F * Mth.TWO_PI;
            float far = in ? radius : 0.4F;
            Bit spark = new Bit(Bit.SPARK, x + Mth.cos(a) * far, y + 0.6F, z + Mth.sin(a) * far * 0.6F);
            float speed = (in ? -1.0F : 1.0F) * radius / 10.0F;
            spark.vx = Mth.cos(a) * speed;
            spark.vz = Mth.sin(a) * speed * 0.6F;
            spark.vy = 0.0F;
            spark.life = 10;
            spark.size = 0.3F;
            spark.r = ((rgb >> 16) & 255) / 255.0F;
            spark.g = ((rgb >> 8) & 255) / 255.0F;
            spark.b = (rgb & 255) / 255.0F;
            bits.add(spark);
        }
    }

    /** A flash of lightning lighting the whole stage white for a moment. */
    void flash() {
        flashAt = time;
    }

    /** A bolt of lightning from the sky down to (x, 0, z), with its flash. */
    void bolt(float x, float z) {
        List<Vector3f> points = new ArrayList<>();
        float px = x, pz = z;
        for (int i = 8; i >= 0; i--) {
            points.add(new Vector3f(px, i * 1.1F, pz));
            px = x + (RANDOM.nextFloat() - 0.5F) * 0.9F * i / 8.0F;
            pz = z + (RANDOM.nextFloat() - 0.5F) * 0.5F * i / 8.0F;
        }
        points.get(points.size() - 1).set(x, 0.0F, z);
        bolts.add(new Bolt(points, time));
        flash();
    }

    /** A picture shown over the figure for a while, rising a little: the ability just chosen on the menu. */
    void picture(ResourceLocation texture) {
        pictures.add(new Picture(texture, time));
    }

    /** A fireball bursts at (x, y, z): a flash of light, a ball of flame, smoke and embers. */
    void blast(float x, float y, float z) {
        blasts.add(new int[]{time, Float.floatToIntBits(x), Float.floatToIntBits(y), Float.floatToIntBits(z)});
        flames(x, y - 0.6F, z, 1.8F, 1.6F, 14);
        smoke(x, y, z, 1.6F, 6);
        embers(x, y, z, 1.4F, 16);
    }

    /** Tongues of flame licking up from a spot, {@code size} high. */
    void flames(float x, float y, float z, float spread, float size, int count) {
        for (int i = 0; i < count; i++) {
            Bit tongue = new Bit(Bit.TONGUE, x + (RANDOM.nextFloat() - 0.5F) * spread, y, z + (RANDOM.nextFloat() - 0.5F) * spread);
            tongue.vy = 0.02F;
            tongue.life = 8 + RANDOM.nextInt(6);
            tongue.size = size * (0.7F + RANDOM.nextFloat() * 0.5F);
            bits.add(tongue);
        }
    }

    /** Embers drifting up from a spot. */
    void embers(float x, float y, float z, float spread, int count) {
        for (int i = 0; i < count; i++) {
            Bit ember = new Bit(Bit.EMBER, x + (RANDOM.nextFloat() - 0.5F) * spread, y, z + (RANDOM.nextFloat() - 0.5F) * spread);
            ember.vx = (RANDOM.nextFloat() - 0.5F) * 0.04F;
            ember.vz = (RANDOM.nextFloat() - 0.5F) * 0.04F;
            ember.vy = 0.04F + RANDOM.nextFloat() * 0.05F;
            ember.life = 14 + RANDOM.nextInt(16);
            ember.size = 0.1F;
            bits.add(ember);
        }
    }

    /** Smoke rising from a spot. */
    void smoke(float x, float y, float z, float spread, int count) {
        for (int i = 0; i < count; i++) {
            Bit smoke = new Bit(Bit.SMOKE, x + (RANDOM.nextFloat() - 0.5F) * spread, y, z + (RANDOM.nextFloat() - 0.5F) * spread);
            smoke.vy = 0.03F + RANDOM.nextFloat() * 0.02F;
            smoke.life = 24 + RANDOM.nextInt(16);
            smoke.size = 0.6F + RANDOM.nextFloat() * 0.5F;
            bits.add(smoke);
        }
    }

    /** Something crumbles into ash over the box (x0..x1, y0..y1, z0..z1): puffs, and flakes that fall and settle. */
    void ash(float x0, float y0, float z0, float x1, float y1, float z1, int flakes) {
        for (int i = 0; i < flakes / 6 + 2; i++) {
            Bit puff = new Bit(Bit.ASH, Mth.lerp(RANDOM.nextFloat(), x0, x1), Mth.lerp(RANDOM.nextFloat(), y0, y1), Mth.lerp(RANDOM.nextFloat(), z0, z1));
            puff.vy = 0.01F;
            puff.vx = (RANDOM.nextFloat() - 0.5F) * 0.03F;
            puff.vz = (RANDOM.nextFloat() - 0.5F) * 0.03F;
            puff.life = 30 + RANDOM.nextInt(20);
            puff.size = 0.7F + RANDOM.nextFloat() * 0.4F;
            bits.add(puff);
        }
        for (int i = 0; i < flakes; i++) {
            Bit flake = new Bit(Bit.FLAKE, Mth.lerp(RANDOM.nextFloat(), x0, x1), Mth.lerp(RANDOM.nextFloat(), y0, y1), Mth.lerp(RANDOM.nextFloat(), z0, z1));
            flake.vx = (RANDOM.nextFloat() - 0.5F) * 0.05F;
            flake.vz = (RANDOM.nextFloat() - 0.5F) * 0.05F;
            flake.vy = 0.02F + RANDOM.nextFloat() * 0.04F;
            flake.fall = true;
            flake.life = 60 + RANDOM.nextInt(40);
            flake.size = 0.08F + RANDOM.nextFloat() * 0.06F;
            flake.col = Flames.FLAKE + RANDOM.nextInt(Flames.FLAKES);
            bits.add(flake);
        }
    }

    /** A fireball flying from one spot to another over {@code ticks}, {@code size} times the normal ball. */
    Ball throwBall(Vector3f from, Vector3f to, int ticks, float size) {
        Ball ball = new Ball(from, to, time, ticks, size);
        balls.add(ball);
        return ball;
    }

    /** A spot beside the figure's hand (its right), where its fireball forms. */
    Vector3f hand(Actor actor) {
        float yaw = actor.yaw * Mth.DEG_TO_RAD;
        // facing yaw: forward is (-sin, cos); its right hand is (-cos, -sin)
        float fx = -Mth.sin(yaw), fz = Mth.cos(yaw);
        float rx = -fz, rz = fx;
        return new Vector3f(actor.x + fx * 0.45F + rx * 0.35F, actor.y + 1.55F, actor.z + fz * 0.45F + rz * 0.35F);
    }

    // ================================================================== ticking

    void tick() {
        time++;
        healthShownO = healthShown;
        healthShown += (health - healthShown) * 0.35F;
        heartsO = hearts;
        hearts = Mth.approach(hearts, heartsOn ? 1.0F : 0.0F, 0.12F);
        auraShownO = auraShown;
        auraShown += (aura - auraShown) * 0.08F;
        darkShownO = darkShown;
        darkShown += (dark - darkShown) * 0.15F;
        sightShownO = sightShown;
        sightShown += (nightSight - sightShown) * 0.1F;
        if (raining) {
            for (int i = 0; i < 4; i++) {
                Bit drop = new Bit(Bit.RAIN, -3.5F + RANDOM.nextFloat() * 7.0F, 5.0F + RANDOM.nextFloat(), -1.5F + RANDOM.nextFloat() * 3.0F);
                drop.vy = -0.45F;
                drop.life = 13;
                drop.size = 0.28F;
                bits.add(drop);
            }
        }
        bolts.removeIf(bolt -> time - bolt.at > Bolt.TICKS);
        thrown.removeIf(stone -> time - stone.start > stone.ticks);
        icicles.removeIf(icicle -> time - icicle[0] > 22);
        for (Actor actor : actors) {
            actor.tick();
        }
        for (Thing thing : things) {
            thing.tick();
        }
        for (Prop prop : props) {
            prop.tick(this);
        }
        props.removeIf(prop -> prop.gone);
        Iterator<Bit> it = bits.iterator();
        while (it.hasNext()) {
            if (it.next().tick()) {
                it.remove();
            }
        }
        balls.removeIf(ball -> time > ball.start + ball.ticks);
        pictures.removeIf(picture -> time - picture.from > Picture.TICKS);
        blasts.removeIf(blast -> time - blast[0] > 14);
        staminaO = stamina;
        if (lava.size() > 0 && RANDOM.nextFloat() < 0.25F) {
            float[] cell = lava.get(RANDOM.nextInt(lava.size()));
            embers(cell[0] + 0.5F, cell[1] + 0.85F, cell[2] + 0.5F, 0.8F, 1);
        }
    }

    // ================================================================== drawing

    /**
     * Draws the scene. {@code world} is the world pass's pose (the camera's turn only); {@code stage} carries the
     * stage's place, turn and size on top of it. {@code toCamera} turns a point of the scene into the camera's
     * space (the camera at the origin, world axes), for what faces the camera.
     */
    void draw(PoseStack world, PoseStack stage, Hologram.Place place, MultiBufferSource.BufferSource buffers, float partial) {
        Minecraft mc = Minecraft.getInstance();
        int light = LightTexture.FULL_BRIGHT;
        // the stage's light: dark (Noxen's fight), or seen pale in the dark (night sight)
        float darkK = Mth.lerp(partial, darkShownO, darkShown);
        float sightK = Mth.lerp(partial, sightShownO, sightShown);
        float lit = 1.0F - 0.9F * darkK * (1.0F - 0.72F * sightK);
        float lr = lit * (1.0F - 0.35F * sightK), lg = lit * (1.0F - 0.08F * sightK), lb = lit;
        // the solid things first: blocks, lava, the figure and the mobs
        for (Prop prop : props) {
            stage.pushPose();
            stage.translate(prop.x, Mth.lerp(partial, prop.yo, prop.y), prop.z);
            float burnt = 1.0F - 0.8F * prop.dark(partial);
            mc.getBlockRenderer().renderSingleBlock(prop.state, stage, tinted(buffers, lr * burnt, lg * burnt, lb * burnt), light,
                    OverlayTexture.NO_OVERLAY);
            stage.popPose();
        }
        for (Thrown stone : thrown) {
            float k = Mth.clamp((time + partial - stone.start) / stone.ticks, 0.0F, 1.0F);
            Vector3f at = new Vector3f(stone.from).lerp(stone.to, k).add(0.0F, stone.arc * 4.0F * k * (1.0F - k), 0.0F);
            if (stone.state == null) {
                // an item, facing the camera as the game's thrown items do
                Vector3f c = place.toCamera(at);
                world.pushPose();
                world.translate(c.x, c.y, c.z);
                world.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
                world.mulPose(Axis.YP.rotationDegrees(180.0F));
                world.scale(0.45F * Hologram.SCALE, 0.45F * Hologram.SCALE, 0.45F * Hologram.SCALE);
                mc.getItemRenderer().renderStatic(stone.stack, ItemDisplayContext.GROUND, light, OverlayTexture.NO_OVERLAY, world,
                        buffers, level, 0);
                world.popPose();
                continue;
            }
            stage.pushPose();
            stage.translate(at.x, at.y, at.z);
            stage.mulPose(Axis.YP.rotation((time + partial) * 0.5F));
            stage.scale(0.3F, 0.3F, 0.3F);
            stage.translate(-0.5F, -0.5F, -0.5F);
            mc.getBlockRenderer().renderSingleBlock(stone.state, stage, tinted(buffers, lr, lg, lb), light, OverlayTexture.NO_OVERLAY);
            stage.popPose();
        }
        if (darkK > 0.01F) {
            // the night behind it: a dark wall at the back of the stage, so the dark reads as dark through the hologram
            int a = (int) (215 * darkK * (1.0F - 0.55F * sightK));
            int r = (int) (6 + 20 * sightK), g = (int) (8 + 34 * sightK), b = (int) (20 + 18 * sightK);
            VertexConsumer night = buffers.getBuffer(RenderType.textBackground());
            Matrix4f m = stage.last().pose();
            night.vertex(m, -3.4F, -1.0F, -1.05F).color(r, g, b, a).uv2(light).endVertex();
            night.vertex(m, 3.4F, -1.0F, -1.05F).color(r, g, b, a).uv2(light).endVertex();
            night.vertex(m, 3.4F, 4.6F, -1.05F).color(r, g, b, a).uv2(light).endVertex();
            night.vertex(m, -3.4F, 4.6F, -1.05F).color(r, g, b, a).uv2(light).endVertex();
        }
        if (!lava.isEmpty()) {
            VertexConsumer out = buffers.getBuffer(RenderType.entitySolid(InventoryMenu.BLOCK_ATLAS));
            drawLava(stage, lit < 0.999F ? new Tinted(out, lr, lg, lb) : out, light);
        }
        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
        boolean boxes = dispatcher.shouldRenderHitBoxes();
        boolean hideGui = mc.options.hideGui;
        dispatcher.setRenderShadow(false);
        dispatcher.setRenderHitBoxes(false);
        mc.options.hideGui = true; // no name over the figure
        try {
            for (Thing thing : things) {
                if (thing.shown) {
                    dispatcher.render(thing.entity, Mth.lerp(partial, thing.xo, thing.x), Mth.lerp(partial, thing.yo, thing.y),
                            Mth.lerp(partial, thing.zo, thing.z), thing.yaw, partial, stage, tinted(buffers, lr, lg, lb), light);
                }
            }
            for (Actor actor : actors) {
                if (!actor.shown) {
                    continue;
                }
                float burnt = 1.0F - 0.85F * actor.dark(partial);
                float frost = actor.frost(partial);
                MultiBufferSource into = tinted(buffers, lr * burnt * (1.0F - 0.45F * frost), lg * burnt * (1.0F - 0.2F * frost), lb * burnt);
                dispatcher.render(actor.entity, Mth.lerp(partial, actor.xo, actor.x), Mth.lerp(partial, actor.yo, actor.y),
                        Mth.lerp(partial, actor.zo, actor.z), actor.yaw, partial, stage, into, light);
            }
        } finally {
            dispatcher.setRenderShadow(true); // as the game puts it back (InventoryScreen)
            dispatcher.setRenderHitBoxes(boxes);
            mc.options.hideGui = hideGui;
        }
        for (Actor actor : actors) {
            if (actor.shown && actor.burning) {
                drawBurning(world, place, buffers, actor, partial);
            }
        }
        buffers.endBatch();
        if (!icicles.isEmpty()) {
            drawIcicles(stage, buffers, partial, light);
            buffers.endBatch();
        }
        // water and ice last of the solid things: they are see-through, over what is in them
        if (!water.isEmpty() || !ice.isEmpty()) {
            VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
            drawCells(stage, out, water, "block/water_still", 63, 118, 228, 150, true, light, lr, lg, lb);
            drawCells(stage, out, ice, "block/ice", 255, 255, 255, 185, false, light, lr, lg, lb);
            buffers.endBatch();
        }

        // then the light: the disc under it all
        float r = ((legacy.color >> 16) & 255) / 255.0F, g = ((legacy.color >> 8) & 255) / 255.0F, b = (legacy.color & 255) / 255.0F;
        RenderType discType = FireRender.fx(DISC);
        FireRender.quad(buffers.getBuffer(discType), stage.last().pose(), new Vector3f(0.0F, 0.03F, 0.0F), new Vector3f(3.6F, 0.0F, 0.0F),
                new Vector3f(0.0F, 0.0F, -2.0F), 0.0F, 0.0F, 1.0F, 1.0F, 0.32F * r, 0.32F * g, 0.32F * b, 0.0F);
        buffers.endBatch(discType);

        // the legacy's glows round the figure, the fire, smoke and ash, the balls and the blasts
        Matrix4f pose = world.last().pose();
        Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F);
        float t = time + partial;
        RenderType fxType = FireRender.fx(FireRender.SHEET);
        VertexConsumer fx = buffers.getBuffer(fxType);
        if (figure != null) {
            Vector3f c = place.toCamera(figure.centre(partial));
            float aura = Mth.lerp(partial, auraShownO, auraShown) * (0.8F + 0.2F * Mth.sin(t * 0.25F));
            if (aura > 0.01F) {
                glow(fx, pose, c, up, 3.4F, aura * r, aura * g, aura * b);
            }
            float stir = (t - stirAt) / STIR_TICKS;
            if (stir >= 0.0F && stir < 1.0F) {
                float k = Math.min(1.0F, stir / 0.12F) * Math.min(1.0F, (1.0F - stir) / 0.4F) * (0.3F + 0.5F * stirStrength)
                        * (0.6F + 0.6F * stirPulse(t));
                Vector3f over = place.toCamera(figure.centre(partial).add(0.0F, 2.6F, 0.0F));
                glow(fx, pose, over, up, 2.6F * (1.0F + 0.25F * stirPulse(t)), k * r, k * g, k * b);
            }
            float burst = (t - burstAt) / 40.0F;
            if (burst >= 0.0F && burst < 1.0F) {
                float k = burst < 0.12F ? burst / 0.12F : (1.0F - burst) / 0.88F;
                glow(fx, pose, c, up, 2.5F + 7.0F * burst, 1.4F * k * r, 1.4F * k * g, 1.4F * k * b);
            }
        }
        for (int[] blast : blasts) {
            float k = 1.0F - (t - blast[0]) / 12.0F;
            if (k > 0.0F) {
                Vector3f at = place.toCamera(new Vector3f(Float.intBitsToFloat(blast[1]), Float.intBitsToFloat(blast[2]), Float.intBitsToFloat(blast[3])));
                if (blast.length > 4) {
                    // an explosion: white, then gone
                    glow(fx, pose, at, up, 7.0F * (1.2F - 0.4F * k), 1.2F * k * k, 1.15F * k * k, 1.0F * k * k);
                } else {
                    glow(fx, pose, at, up, 6.0F * (1.2F - 0.4F * k), 1.0F * k, 0.55F * k, 0.18F * k);
                }
            }
        }
        for (Bolt bolt : bolts) {
            float age = t - bolt.at;
            float k = age < 0.0F ? 0.0F : (1.0F - age / Bolt.TICKS) * (0.7F + 0.3F * Mth.sin(age * 3.1F));
            if (k > 0.0F) {
                for (int i = 0; i + 1 < bolt.points.size(); i++) {
                    Vector3f a = bolt.points.get(i), b2 = bolt.points.get(i + 1);
                    for (float f = 0.0F; f < 1.0F; f += 0.2F) {
                        Vector3f at = place.toCamera(new Vector3f(a).lerp(b2, f));
                        glow(fx, pose, at, up, 0.9F, 0.75F * k, 0.8F * k, 1.0F * k);
                        glow(fx, pose, at, up, 0.35F, 1.0F * k, 1.0F * k, 1.0F * k);
                    }
                }
            }
        }
        float flash = 1.0F - (t - flashAt) / 6.0F;
        if (flash > 0.0F && flash <= 1.0F) {
            glow(fx, pose, place.toCamera(new Vector3f(0.0F, 1.5F, 0.0F)), up, 16.0F, 0.6F * flash, 0.65F * flash, 0.75F * flash);
        }
        for (Ball ball : balls) {
            float k = Mth.clamp((t - ball.start) / ball.ticks, 0.0F, 1.0F);
            Vector3f at = new Vector3f(ball.from).lerp(ball.to, k);
            Flames.ball(fx, pose, place.toCamera(at), BALL_RADIUS * ball.size * Hologram.SCALE, t, up, 1.0F);
        }
        for (Bit bit : bits) {
            bit.draw(fx, pose, place, partial, up);
        }
        buffers.endBatch(fxType);

        // over the figure: its hearts, the clock, the stamina bar, pictures; and the legacy's own picture rising
        if (figure != null) {
            Vector3f over = figure.centre(partial).add(0.0F, 1.5F, 0.0F);
            float heartsShown = Mth.lerp(partial, heartsO, hearts);
            if (heartsShown > 0.01F) {
                drawHearts(world, place, buffers, over, Mth.lerp(partial, healthShownO, healthShown), heartsShown);
                over.add(0.0F, 0.42F, 0.0F);
            }
            if (!owned.isEmpty()) {
                // the legacies it has, in a row
                float step = 0.62F;
                for (int i = 0; i < owned.size(); i++) {
                    float x = (i - (owned.size() - 1) / 2.0F) * step;
                    Vector3f at = new Vector3f(over).add(0.0F, 0.25F, 0.0F);
                    billboardTexture(world, place, buffers, owned.get(i).icon(), sideways(place, at, x), 0.5F * Hologram.SCALE, 0.95F);
                }
                over.add(0.0F, 0.55F, 0.0F);
            }
            float bar = staminaO < 0.0F ? stamina : Mth.lerp(partial, staminaO, stamina);
            if (bar >= 0.0F) {
                drawStamina(world, place, buffers, over, bar);
                over.add(0.0F, 0.3F, 0.0F);
            }
            if (clock >= 0.0F) {
                int seconds = Mth.ceil(clock);
                String text = (seconds / 60) + ":" + String.format("%02d", seconds % 60);
                PoseStack at = billboard(world, place.toCamera(new Vector3f(over).add(0.0F, 0.15F, 0.0F)), 0.03F * Hologram.SCALE);
                mc.font.drawInBatch(text, -mc.font.width(text) / 2.0F, -4.0F, 0xFFE8ECF4, false, at.last().pose(), buffers,
                        Font.DisplayMode.NORMAL, 0x40000000, LightTexture.FULL_BRIGHT);
                world.popPose();
                over.add(0.0F, 0.5F, 0.0F);
            }
            for (Picture picture : pictures) {
                float k = (t - picture.from) / Picture.TICKS;
                float alpha = Math.min(1.0F, k / 0.15F) * Math.min(1.0F, (1.0F - k) / 0.3F);
                billboardTexture(world, place, buffers, picture.texture, new Vector3f(over).add(0.0F, 0.3F + 0.4F * k, 0.0F),
                        0.9F * Hologram.SCALE, alpha);
            }
            float stir = (t - stirAt) / STIR_TICKS;
            if (stir >= 0.0F && stir < 1.0F) {
                float k = Math.min(1.0F, stir / 0.12F) * Math.min(1.0F, (1.0F - stir) / 0.4F) * (0.4F + 0.6F * stirStrength);
                billboardTexture(world, place, buffers, legacy.icon(), new Vector3f(over).add(0.0F, 0.5F, 0.0F),
                        0.8F * Hologram.SCALE * (1.0F + 0.08F * stirPulse(t)), k);
            }
            float rise = (t - burstAt) / 60.0F;
            if (rise >= 0.0F && rise < 1.0F) {
                float k = rise < 0.2F ? rise / 0.2F : rise > 0.75F ? (1.0F - rise) / 0.25F : 1.0F;
                Vector3f top = new Vector3f(over).add(0.0F, 0.3F + 1.0F * (1.0F - (1.0F - rise) * (1.0F - rise)), 0.0F);
                billboardTexture(world, place, buffers, burstLegacy.icon(), top, 1.2F * Hologram.SCALE, k);
            }
        }
        buffers.endBatch();
    }

    /** A point {@code x} scene units to the viewer's right of {@code at}, as the camera sees it (a row facing you). */
    private static Vector3f sideways(Hologram.Place place, Vector3f at, float x) {
        Vector3f c = place.toCamera(at);
        Vector3f right = new Vector3f(-c.z, 0.0F, c.x);
        if (right.lengthSquared() < 1.0E-6F) {
            right.set(1.0F, 0.0F, 0.0F);
        }
        right.normalize().mul(x * Hologram.SCALE);
        Vector3f moved = place.toCamera(new Vector3f(at));
        return toScene(place, moved.add(right));
    }

    /** {@link Hologram.Place#toCamera} undone: a camera point back into the scene's space. */
    private static Vector3f toScene(Hologram.Place place, Vector3f camera) {
        Vector3f zero = place.toCamera(new Vector3f());
        Vector3f ex = place.toCamera(new Vector3f(1.0F, 0.0F, 0.0F)).sub(zero);
        Vector3f ez = place.toCamera(new Vector3f(0.0F, 0.0F, 1.0F)).sub(zero);
        Vector3f d = new Vector3f(camera).sub(zero);
        float sx = ex.lengthSquared(), sz = ez.lengthSquared();
        return new Vector3f(d.dot(ex) / sx, d.y / Hologram.SCALE, d.dot(ez) / sz);
    }

    /** A soft round glow facing the camera: pure light, {@code size} scene units across. */
    private static void glow(VertexConsumer out, Matrix4f pose, Vector3f at, Vector3f up, float size, float r, float g, float b) {
        Flames.sprite(out, pose, at, up, 0.0F, size * Hologram.SCALE, Flames.GLOW, Flames.BITS, r, g, b, 0.0F);
    }

    /**
     * The game's own fire over a burning figure or mob (Human Fireball, lava), as the game draws it, turned to
     * the camera. The game turns it by the camera's own turn, which in the turned scene leaves it facing away.
     */
    private static void drawBurning(PoseStack world, Hologram.Place place, MultiBufferSource buffers, Actor actor, float partial) {
        TextureAtlasSprite fire0 = ModelBakery.FIRE_0.sprite();
        TextureAtlasSprite fire1 = ModelBakery.FIRE_1.sprite();
        Vector3f feet = place.toCamera(new Vector3f(Mth.lerp(partial, actor.xo, actor.x), Mth.lerp(partial, actor.yo, actor.y),
                Mth.lerp(partial, actor.zo, actor.z)));
        float size = actor.entity.getBbWidth() * 1.4F * Hologram.SCALE;
        Vector3f toCamera = new Vector3f(-feet.x, 0.0F, -feet.z);
        if (toCamera.lengthSquared() < 1.0E-6F) {
            toCamera.set(0.0F, 0.0F, 1.0F);
        }
        toCamera.normalize();
        Vector3f across = new Vector3f(toCamera.z, 0.0F, -toCamera.x);
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        Matrix4f m = world.last().pose();
        Matrix3f n = world.last().normal();
        float half = 0.5F, rise = 0.0F, back = 0.0F;
        float left = actor.entity.getBbHeight() / (actor.entity.getBbWidth() * 1.4F);
        float front = 0.3F - (int) left * 0.02F;
        for (int layer = 0; left > 0.0F; layer++) {
            TextureAtlasSprite sprite = layer % 2 == 0 ? fire0 : fire1;
            float u0 = sprite.getU0(), u1 = sprite.getU1(), v0 = sprite.getV0(), v1 = sprite.getV1();
            if (layer / 2 % 2 == 0) {
                float swap = u1;
                u1 = u0;
                u0 = swap;
            }
            Vector3f base = new Vector3f(toCamera).mul((front - back) * size).add(feet).add(0.0F, rise * size, 0.0F);
            Vector3f side = new Vector3f(across).mul(half * size);
            float top = 1.4F * size;
            vertex(out, m, n, base.x + side.x, base.y, base.z + side.z, u1, v1, LightTexture.FULL_BRIGHT, 0, 1, 0);
            vertex(out, m, n, base.x - side.x, base.y, base.z - side.z, u0, v1, LightTexture.FULL_BRIGHT, 0, 1, 0);
            vertex(out, m, n, base.x - side.x, base.y + top, base.z - side.z, u0, v0, LightTexture.FULL_BRIGHT, 0, 1, 0);
            vertex(out, m, n, base.x + side.x, base.y + top, base.z + side.z, u1, v0, LightTexture.FULL_BRIGHT, 0, 1, 0);
            left -= 0.45F;
            rise += 0.45F;
            half *= 0.9F;
            back += 0.03F;
        }
    }

    /**
     * See-through cells (water, ice) of {@code sprite} tinted (cr, cg, cb), their faces between two cells of the same
     * left out; a fluid's top sits just under the top of its cell.
     */
    private static void drawCells(PoseStack stage, VertexConsumer out, List<float[]> cells, String sprite, int cr, int cg, int cb, int a,
                                  boolean fluid, int light, float lr, float lg, float lb) {
        if (cells.isEmpty()) {
            return;
        }
        TextureAtlasSprite tex = Minecraft.getInstance().getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS)
                .getSprite(new ResourceLocation(sprite));
        Matrix4f m = stage.last().pose();
        Matrix3f n = stage.last().normal();
        float u0 = tex.getU0(), u1 = tex.getU1(), v0 = tex.getV0(), v1 = tex.getV1();
        int r = (int) (cr * lr), g = (int) (cg * lg), b = (int) (cb * lb);
        List<float[]> water = cells;
        for (float[] cell : cells) {
            float x = cell[0], y = cell[1], z = cell[2];
            float top = !fluid || has(water, x, y + 1, z) ? y + 1.0F : y + 0.875F;
            if (!has(water, x, y + 1, z)) {
                wv(out, m, n, x, top, z, u0, v0, r, g, b, a, light, 0, 1, 0);
                wv(out, m, n, x, top, z + 1, u0, v1, r, g, b, a, light, 0, 1, 0);
                wv(out, m, n, x + 1, top, z + 1, u1, v1, r, g, b, a, light, 0, 1, 0);
                wv(out, m, n, x + 1, top, z, u1, v0, r, g, b, a, light, 0, 1, 0);
            }
            if (!has(water, x, y, z + 1)) { // the face towards you
                wv(out, m, n, x, y, z + 1, u0, v1, r, g, b, a, light, 0, 0, 1);
                wv(out, m, n, x + 1, y, z + 1, u1, v1, r, g, b, a, light, 0, 0, 1);
                wv(out, m, n, x + 1, top, z + 1, u1, v0, r, g, b, a, light, 0, 0, 1);
                wv(out, m, n, x, top, z + 1, u0, v0, r, g, b, a, light, 0, 0, 1);
            }
            if (!has(water, x - 1, y, z)) {
                wv(out, m, n, x, y, z, u0, v1, r, g, b, a, light, -1, 0, 0);
                wv(out, m, n, x, y, z + 1, u1, v1, r, g, b, a, light, -1, 0, 0);
                wv(out, m, n, x, top, z + 1, u1, v0, r, g, b, a, light, -1, 0, 0);
                wv(out, m, n, x, top, z, u0, v0, r, g, b, a, light, -1, 0, 0);
            }
            if (!has(water, x + 1, y, z)) {
                wv(out, m, n, x + 1, y, z + 1, u0, v1, r, g, b, a, light, 1, 0, 0);
                wv(out, m, n, x + 1, y, z, u1, v1, r, g, b, a, light, 1, 0, 0);
                wv(out, m, n, x + 1, top, z, u1, v0, r, g, b, a, light, 1, 0, 0);
                wv(out, m, n, x + 1, top, z + 1, u0, v0, r, g, b, a, light, 1, 0, 0);
            }
        }
    }

    /** Glacen's icicles: the evoker fangs' model with the icicles texture, as IciclesRenderer draws them. */
    private void drawIcicles(PoseStack stage, MultiBufferSource buffers, float partial, int light) {
        if (iciclesModel == null) {
            iciclesModel = new EvokerFangsModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.EVOKER_FANGS));
        }
        VertexConsumer out = buffers.getBuffer(iciclesModel.renderType(ICICLES));
        for (int[] icicle : icicles) {
            float progress = Math.min(1.0F, (time - icicle[0] + partial) / 20.0F);
            float size = progress > 0.9F ? 2.0F * (1.0F - progress) / 0.1F : 2.0F;
            stage.pushPose();
            stage.translate(Float.intBitsToFloat(icicle[1]), 0.0F, Float.intBitsToFloat(icicle[2]));
            stage.scale(-size, -size, size);
            stage.translate(0.0F, -0.626F, 0.0F);
            stage.scale(0.5F, 0.5F, 0.5F);
            iciclesModel.setupAnim(figure != null ? figure.entity : null, progress, 0.0F, 0.0F, 0.0F, 0.0F);
            iciclesModel.renderToBuffer(stage, out, light, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
            stage.popPose();
        }
    }

    private static boolean has(List<float[]> cells, float x, float y, float z) {
        for (float[] cell : cells) {
            if (cell[0] == x && cell[1] == y && cell[2] == z) {
                return true;
            }
        }
        return false;
    }

    private static void wv(VertexConsumer out, Matrix4f m, Matrix3f n, float x, float y, float z, float u, float v, int r, int g, int b,
                           int a, int light, float nx, float ny, float nz) {
        out.vertex(m, x, y, z).color(r, g, b, a).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(n, nx, ny, nz).endVertex();
    }

    private void drawLava(PoseStack stage, VertexConsumer out, int light) {
        TextureAtlasSprite sprite = Minecraft.getInstance().getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS)
                .getSprite(new ResourceLocation("block/lava_still"));
        Matrix4f m = stage.last().pose();
        Matrix3f n = stage.last().normal();
        float u0 = sprite.getU0(), u1 = sprite.getU1(), v0 = sprite.getV0(), v1 = sprite.getV1();
        for (float[] cell : lava) {
            float x = cell[0], y = cell[1] + 0.875F, z = cell[2];
            vertex(out, m, n, x, y, z, u0, v0, light, 0, 1, 0);
            vertex(out, m, n, x, y, z + 1, u0, v1, light, 0, 1, 0);
            vertex(out, m, n, x + 1, y, z + 1, u1, v1, light, 0, 1, 0);
            vertex(out, m, n, x + 1, y, z, u1, v0, light, 0, 1, 0);
        }
    }

    private static void vertex(VertexConsumer out, Matrix4f m, Matrix3f n, float x, float y, float z, float u, float v, int light,
                               float nx, float ny, float nz) {
        out.vertex(m, x, y, z).color(255, 255, 255, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(n, nx, ny, nz).endVertex();
    }

    /** The figure's hearts in a row at {@code over}, facing you: full, half and empty, as the game draws them. */
    private void drawHearts(PoseStack world, Hologram.Place place, MultiBufferSource buffers, Vector3f over, float health, float alpha) {
        PoseStack pose = billboard(world, place.toCamera(over), 0.022F * Hologram.SCALE);
        VertexConsumer out = buffers.getBuffer(RenderType.text(HEARTS));
        Matrix4f m = pose.last().pose();
        int a = (int) (alpha * 255.0F);
        // at two hearts or less they shake, as the game's do
        boolean low = health <= 4.5F;
        for (int i = 0; i < 10; i++) {
            float x = -45.0F + i * 9.0F;
            float y = low ? ((time / 2 + i * 7) % 3 == 0 ? -1.0F : 0.0F) : 0.0F;
            heart(out, m, x, y, 16, a);
            float left = health - i * 2.0F;
            // the game's own hearts: red, or frozen in powder snow
            if (left >= 1.5F) {
                heart(out, m, x, y, frozenHearts ? 178 : 52, a);
            } else if (left >= 0.5F) {
                heart(out, m, x, y, frozenHearts ? 187 : 61, a);
            }
        }
        world.popPose();
    }

    /** The stamina bar at {@code over}, as the HUD draws it, filled to {@code filled} (0 to 1). */
    private void drawStamina(PoseStack world, Hologram.Place place, MultiBufferSource buffers, Vector3f over, float filled) {
        PoseStack pose = billboard(world, place.toCamera(over), 0.011F * Hologram.SCALE);
        VertexConsumer out = buffers.getBuffer(RenderType.text(StaminaBarTexture.ID));
        Matrix4f m = pose.last().pose();
        float w = StaminaBarTexture.WIDTH, h = StaminaBarTexture.HEIGHT * 3.0F;
        rect(out, m, -w / 2.0F, 0.0F, w, h, 0.0F, 0.0F, 1.0F, 0.5F);
        float k = Mth.clamp(filled, 0.0F, 1.0F);
        rect(out, m, -w / 2.0F, 0.0F, w * k, h, 0.0F, 0.5F, k, 1.0F);
        world.popPose();
    }

    private static void rect(VertexConsumer out, Matrix4f m, float x, float y, float w, float h, float u0, float v0, float u1, float v1) {
        out.vertex(m, x, y, 0).color(255, 255, 255, 255).uv(u0, v0).uv2(LightTexture.FULL_BRIGHT).endVertex();
        out.vertex(m, x, y + h, 0).color(255, 255, 255, 255).uv(u0, v1).uv2(LightTexture.FULL_BRIGHT).endVertex();
        out.vertex(m, x + w, y + h, 0).color(255, 255, 255, 255).uv(u1, v1).uv2(LightTexture.FULL_BRIGHT).endVertex();
        out.vertex(m, x + w, y, 0).color(255, 255, 255, 255).uv(u1, v0).uv2(LightTexture.FULL_BRIGHT).endVertex();
    }

    private static void heart(VertexConsumer out, Matrix4f m, float x, float y, int u, int a) {
        float u0 = u / 256.0F, u1 = (u + 9) / 256.0F, v0 = 0.0F, v1 = 9 / 256.0F;
        out.vertex(m, x, y, 0).color(255, 255, 255, a).uv(u0, v0).uv2(LightTexture.FULL_BRIGHT).endVertex();
        out.vertex(m, x, y + 9, 0).color(255, 255, 255, a).uv(u0, v1).uv2(LightTexture.FULL_BRIGHT).endVertex();
        out.vertex(m, x + 9, y + 9, 0).color(255, 255, 255, a).uv(u1, v1).uv2(LightTexture.FULL_BRIGHT).endVertex();
        out.vertex(m, x + 9, y, 0).color(255, 255, 255, a).uv(u1, v0).uv2(LightTexture.FULL_BRIGHT).endVertex();
    }

    private static void billboardTexture(PoseStack world, Hologram.Place place, MultiBufferSource buffers, ResourceLocation texture,
                                         Vector3f at, float size, float alpha) {
        PoseStack pose = billboard(world, place.toCamera(at), size / 2.0F);
        VertexConsumer out = buffers.getBuffer(RenderType.text(texture));
        Matrix4f m = pose.last().pose();
        int a = (int) (alpha * 255.0F);
        out.vertex(m, -1, -1, 0).color(255, 255, 255, a).uv(0, 0).uv2(LightTexture.FULL_BRIGHT).endVertex();
        out.vertex(m, -1, 1, 0).color(255, 255, 255, a).uv(0, 1).uv2(LightTexture.FULL_BRIGHT).endVertex();
        out.vertex(m, 1, 1, 0).color(255, 255, 255, a).uv(1, 1).uv2(LightTexture.FULL_BRIGHT).endVertex();
        out.vertex(m, 1, -1, 0).color(255, 255, 255, a).uv(1, 0).uv2(LightTexture.FULL_BRIGHT).endVertex();
        world.popPose();
    }

    /** Pushes a pose at {@code at} (camera space) facing the camera, x to the right and y down, {@code scale} a unit. */
    static PoseStack billboard(PoseStack world, Vector3f at, float scale) {
        world.pushPose();
        world.translate(at.x, at.y, at.z);
        world.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
        world.scale(-scale, -scale, scale);
        return world;
    }

    /** Every vertex drawn into it darkened or tinted by (r, g, b): burning to ash, frost, the dark; as it is when all are 1. */
    private static MultiBufferSource tinted(MultiBufferSource buffers, float r, float g, float b) {
        if (r > 0.999F && g > 0.999F && b > 0.999F) {
            return buffers;
        }
        return type -> new Tinted(buffers.getBuffer(type), r, g, b);
    }

    // ================================================================== the parts

    /**
     * A block of the scene. It can burn as a fireball's blast makes blocks burn (piece 14): Lumen's flames on it a
     * while, then it crumbles into ash and leaves a little pile of it, or (the ground) it chars.
     */
    final class Prop {
        BlockState state;
        final float x, z;
        float y, yo;
        private int burnAt = -1;
        private int fallAt = -1;
        private int fallTicks;
        private float fallFrom, fallTo;
        private int burnTicks;
        /** What it chars into; null: it burns away into ash. */
        @Nullable
        private BlockState charsInto;
        boolean gone;

        Prop(BlockState state, float x, float y, float z) {
            this.state = state;
            this.x = x;
            this.y = this.yo = y;
            this.z = z;
        }

        /** It falls (as sand does) to {@code to}, gathering speed, over {@code ticks}. */
        void fallTo(float to, int ticks) {
            fallAt = time;
            fallTicks = ticks;
            fallFrom = y;
            fallTo = to;
        }

        /** It is put back at {@code to} at once. */
        void place(float to) {
            y = yo = to;
            fallAt = -1;
        }

        /** It burns for {@code ticks}, darkening, then crumbles into ash. */
        void burnAway(int ticks) {
            burnAt = time;
            burnTicks = ticks;
            charsInto = null;
        }

        /** It burns on its top for {@code ticks}, then is {@code into}. */
        void charInto(int ticks, BlockState into) {
            burnAt = time;
            burnTicks = ticks;
            charsInto = into;
        }

        void remove() {
            gone = true;
        }

        /** It has been set burning (burnAway or charInto). */
        boolean caught() {
            return burnAt >= 0;
        }

        float dark(float partial) {
            if (burnAt < 0 || charsInto != null) {
                return 0.0F;
            }
            return Mth.clamp((time + partial - burnAt) / burnTicks, 0.0F, 1.0F);
        }

        void tick(Stage stage) {
            yo = y;
            if (fallAt >= 0) {
                float k = Mth.clamp((time - fallAt) / (float) fallTicks, 0.0F, 1.0F);
                y = Mth.lerp(k * k, fallFrom, fallTo);
                if (k >= 1.0F) {
                    fallAt = -1;
                }
            }
            if (burnAt < 0) {
                return;
            }
            int age = time - burnAt;
            if (age < burnTicks) {
                float strength = Math.min(1.0F, age / 6.0F);
                float top = y + (state.isCollisionShapeFullBlock(level, net.minecraft.core.BlockPos.ZERO) ? 1.0F : 0.4F);
                if (RANDOM.nextFloat() < 0.9F * strength) {
                    flames(x + 0.5F, top - 0.1F, z + 0.5F, 0.9F, charsInto != null ? 0.6F : 1.0F, 1);
                }
                if (RANDOM.nextFloat() < 0.15F) {
                    smoke(x + 0.5F, top + 0.3F, z + 0.5F, 0.6F, 1);
                }
                if (RANDOM.nextFloat() < 0.15F) {
                    embers(x + 0.5F, top, z + 0.5F, 0.8F, 1);
                }
            } else if (age == burnTicks) {
                burnAt = -1;
                if (charsInto != null) {
                    state = charsInto;
                } else {
                    ash(x, y, z, x + 1, y + 1, z + 1, 22);
                    state = ModContent.ASH.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 2);
                }
            }
        }
    }

    /** A figure or a mob of the scene. */
    final class Actor {
        final LivingEntity entity;
        float x, y, z, xo, yo, zo;
        float yaw;
        boolean shown = true;
        boolean burning;
        private int swing = -1;
        private int burnedAt = -1;
        private int diedAt = -1;
        private float darkO;
        private float dark;
        /** Frost over it (0 to 1): freezing in powder snow. */
        float frost;
        private float frostShown;
        private float frostShownO;

        Actor(LivingEntity entity, float x, float y, float z, float yaw) {
            this.entity = entity;
            this.x = this.xo = x;
            this.y = this.yo = y;
            this.z = this.zo = z;
            this.yaw = yaw;
            entity.yBodyRot = entity.yBodyRotO = yaw;
            entity.yHeadRot = entity.yHeadRotO = yaw;
            entity.setYRot(yaw);
            entity.yRotO = yaw;
        }

        void moveTo(float x, float y, float z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        void face(float yaw) {
            this.yaw = yaw;
        }

        void hurt() {
            entity.hurtTime = 10;
            entity.hurtDuration = 10;
        }

        void swing() {
            swing = 0;
            entity.swingingArm = InteractionHand.MAIN_HAND;
            entity.swinging = true;
        }

        /** It burns with the game's own fire (drawn by the stage, see drawBurning). */
        void onFire(boolean on) {
            burning = on;
        }

        /** Burned by Lumen: Lumen's flames over it, it darkens to a husk and crumbles into ash (no vanilla fire). */
        void incinerate() {
            burnedAt = time;
            hurt();
        }

        /** Killed as the game kills: it turns red, falls over and goes up in a puff. */
        void die() {
            diedAt = time;
            hurt();
        }

        /** Back on its feet at (x, y, z), as after respawning. */
        void revive(float x, float y, float z) {
            diedAt = -1;
            entity.deathTime = 0;
            shown = true;
            jumpTo(x, y, z);
        }

        /** At (x, y, z) at once, not moving there (a teleport). */
        void jumpTo(float x, float y, float z) {
            this.x = this.xo = x;
            this.y = this.yo = y;
            this.z = this.zo = z;
        }

        Vector3f centre() {
            return new Vector3f(x, y + entity.getBbHeight() * 0.55F, z);
        }

        Vector3f centre(float partial) {
            return new Vector3f(Mth.lerp(partial, xo, x), Mth.lerp(partial, yo, y) + entity.getBbHeight() * 0.55F, Mth.lerp(partial, zo, z));
        }

        float dark(float partial) {
            return Mth.lerp(partial, darkO, dark);
        }

        float frost(float partial) {
            return Mth.lerp(partial, frostShownO, frostShown);
        }

        /** Running on the spot: its legs go as at a run while it stays where it is. */
        boolean running;

        /** {@code stack} in its main hand. */
        void hold(ItemStack stack) {
            entity.setItemSlot(EquipmentSlot.MAINHAND, stack);
        }

        /** Shaking with cold and frozen in place, as Ice Hands leaves it ({@code on} false thaws it). */
        void frozenSolid(boolean on) {
            entity.setTicksFrozen(on ? 1000 : 0);
            frost = on ? 1.0F : 0.0F;
        }

        /** Unseen (Novis): the game does not draw an invisible body. */
        void invisible(boolean unseen) {
            entity.setInvisible(unseen);
        }

        void tick() {
            frostShownO = frostShown;
            frostShown += (frost - frostShown) * 0.1F;
            float dx = x - xo, dz = z - zo;
            xo = x;
            yo = y;
            zo = z;
            entity.walkAnimation.update(running ? 1.0F : Math.min(Mth.sqrt(dx * dx + dz * dz) * 4.0F, 1.0F), 0.4F);
            entity.yBodyRotO = entity.yBodyRot;
            entity.yHeadRotO = entity.yHeadRot;
            entity.yRotO = entity.getYRot();
            entity.yBodyRot = yaw;
            entity.yHeadRot = yaw;
            entity.setYRot(yaw);
            entity.tickCount++;
            if (entity.hurtTime > 0) {
                entity.hurtTime--;
            }
            entity.oAttackAnim = entity.attackAnim;
            if (swing >= 0) {
                swing++;
                entity.attackAnim = swing / 6.0F;
                if (swing >= 6) {
                    swing = -1;
                    entity.swinging = false;
                    entity.attackAnim = 0.0F;
                }
            }
            if (entity instanceof Player player) {
                HandFire.tick(player);
                BodyFire.tick(player);
            }
            darkO = dark;
            if (burnedAt >= 0 && shown) {
                int age = time - burnedAt;
                dark = Mth.clamp(age / (float) ASH_DARKEN, 0.0F, 1.0F);
                float w = entity.getBbWidth();
                float h = entity.getBbHeight();
                // the flames spread over it from where it was struck, quickly (Incineration.SPREAD_TICKS)
                int tongues = Math.min(3, 1 + age / 3);
                for (int i = 0; i < tongues; i++) {
                    flames(x, y + RANDOM.nextFloat() * h * 0.8F, z, w * 1.1F, 0.6F + 0.4F * h, 1);
                }
                if (RANDOM.nextFloat() < 0.3F) {
                    embers(x, y + h * 0.6F, z, w, 1);
                }
                if (age >= ASH_DARKEN + 6) {
                    shown = false;
                    ash(x - w / 2.0F, y, z - w / 2.0F, x + w / 2.0F, y + h, z + w / 2.0F, 30);
                }
            }
            if (diedAt >= 0 && shown) {
                entity.deathTime = time - diedAt;
                if (entity.deathTime >= 20) {
                    shown = false;
                    smoke(x, y + 0.4F, z, entity.getBbWidth() * 1.5F, 8);
                }
            }
        }
    }

    /** A picture over the figure from tick {@code from}. */
    private record Picture(ResourceLocation texture, int from) {
        static final int TICKS = 40;
    }

    /** A fireball in flight. */
    record Ball(Vector3f from, Vector3f to, int start, int ticks, float size) {
    }

    /** A block (or, with no block, an item) in flight. */
    private record Thrown(@Nullable BlockState state, ItemStack stack, Vector3f from, Vector3f to, int start, int ticks, float arc) {
    }

    /** Something of the scene that is not alive: an arrow, an item on the ground. */
    final class Thing {
        final Entity entity;
        float x, y, z, xo, yo, zo;
        float yaw;
        boolean shown = true;

        Thing(Entity entity, float x, float y, float z) {
            this.entity = entity;
            jumpTo(x, y, z);
        }

        void moveTo(float x, float y, float z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        void jumpTo(float x, float y, float z) {
            this.x = this.xo = x;
            this.y = this.yo = y;
            this.z = this.zo = z;
        }

        /** Turned to fly along (dx, dy, dz), as the game turns an arrow. */
        void aim(float dx, float dy, float dz) {
            float yRot = (float) Math.toDegrees(Math.atan2(dx, dz));
            float xRot = (float) Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
            entity.setYRot(yRot);
            entity.setXRot(xRot);
            entity.yRotO = yRot;
            entity.xRotO = xRot;
            yaw = yRot;
        }

        void tick() {
            xo = x;
            yo = y;
            zo = z;
            entity.yRotO = entity.getYRot();
            entity.xRotO = entity.getXRot();
            entity.tickCount++;
        }
    }

    /** A bolt of lightning: its jagged path from the sky down, from tick {@code at}. */
    private record Bolt(List<Vector3f> points, int at) {
        static final int TICKS = 8;
    }

    /** One bit of the hologram's fire, smoke or ash, moving in the scene's space. */
    private static final class Bit {
        static final int TONGUE = 0, EMBER = 1, SMOKE = 2, ASH = 3, FLAKE = 4, SPARK = 5, BUBBLE = 6, SNOW = 7, RAIN = 8, DUST = 9;
        final int kind;
        float x, y, z, xo, yo, zo, vx, vy, vz;
        int age, life;
        float size;
        int col;
        boolean fall;
        boolean resting;
        float r = 1.0F, g = 1.0F, b = 1.0F;
        final float roll = RANDOM.nextFloat() * Mth.TWO_PI;

        Bit(int kind, float x, float y, float z) {
            this.kind = kind;
            this.x = this.xo = x;
            this.y = this.yo = y;
            this.z = this.zo = z;
        }

        /** True when it is done. */
        boolean tick() {
            xo = x;
            yo = y;
            zo = z;
            if (++age >= life) {
                return true;
            }
            if (resting) {
                return false;
            }
            if (fall) {
                vy -= 0.008F;
                vx += (RANDOM.nextFloat() - 0.5F) * 0.02F;
                vz += (RANDOM.nextFloat() - 0.5F) * 0.02F;
                vx *= 0.9F;
                vy *= 0.92F;
                vz *= 0.9F;
            } else if (kind == SPARK) {
                vy -= 0.004F;
                vx *= 0.93F;
                vy *= 0.93F;
                vz *= 0.93F;
            } else if (kind == BUBBLE || kind == SNOW) {
                vx += (RANDOM.nextFloat() - 0.5F) * 0.012F;
                vz += (RANDOM.nextFloat() - 0.5F) * 0.012F;
                vx *= 0.9F;
                vz *= 0.9F;
            }
            if (kind == RAIN && y + vy < 0.0F) {
                return true;
            }
            x += vx;
            y += vy;
            z += vz;
            if (fall && y <= 0.02F && Math.abs(x) < 2.5F && Math.abs(z) < 1.0F) {
                y = 0.02F;
                resting = true;
            }
            return false;
        }

        void draw(VertexConsumer out, Matrix4f pose, Hologram.Place place, float partial, Vector3f up) {
            float t = Mth.clamp((age + partial) / life, 0.0F, 1.0F);
            float fade = Math.min(1.0F, t / 0.1F) * Math.min(1.0F, (1.0F - t) / 0.3F);
            Vector3f p = place.toCamera(new Vector3f(Mth.lerp(partial, xo, x), Mth.lerp(partial, yo, y), Mth.lerp(partial, zo, z)));
            float s = size * Hologram.SCALE;
            switch (kind) {
                case TONGUE -> Flames.tongue(out, pose, p, up, s * 0.75F, s * 1.3F, t * 8.0F, fade, fade, fade, fade);
                case EMBER -> Flames.sprite(out, pose, p, up, roll, s, Flames.EMBER, Flames.BITS, fade, fade, fade, 0.0F);
                case SMOKE -> Flames.staged(out, pose, p, up, roll, s * (0.6F + t), s * (0.6F + t), Flames.SMOKE, t * 8.0F, false,
                        0.08F * fade, 0.08F * fade, 0.08F * fade, 0.45F * fade);
                case ASH -> Flames.staged(out, pose, p, up, roll, s * (0.7F + 0.5F * t), s * (0.7F + 0.5F * t), Flames.ASH, t * 8.0F, false,
                        0.5F * fade, 0.5F * fade, 0.5F * fade, 0.8F * fade);
                case FLAKE -> Flames.sprite(out, pose, p, up, roll + age * 0.1F, s, col, Flames.BITS, 0.25F * fade, 0.25F * fade, 0.25F * fade, fade);
                case BUBBLE -> Flames.sprite(out, pose, p, up, roll, s, Flames.GLOW, Flames.BITS, 0.45F * fade, 0.65F * fade, 0.9F * fade, 0.0F);
                case SNOW -> Flames.sprite(out, pose, p, up, roll, s, Flames.GLOW, Flames.BITS, 0.75F * fade, 0.8F * fade, 0.9F * fade, 0.0F);
                case RAIN -> Flames.stretched(out, pose, p, up, s * 0.25F, s * 2.4F, Flames.DROP, Flames.BITS, 0.3F, 0.38F, 0.55F, 0.35F);
                case DUST -> Flames.staged(out, pose, p, up, roll, s * (0.7F + 0.5F * t), s * (0.7F + 0.5F * t), Flames.ASH, t * 8.0F, false,
                        r * 0.7F * fade, g * 0.7F * fade, b * 0.7F * fade, 0.8F * fade);
                default -> Flames.sprite(out, pose, p, up, roll, s, Flames.GLOW, Flames.BITS, r * fade, g * fade, b * fade, 0.0F);
            }
        }
    }

    /** The figure: a player that is never in the world, drawn in your own skin, with the parts of it you show. */
    private static final class Figure extends RemotePlayer {
        Figure(ClientLevel level) {
            super(level, new GameProfile(UUID.randomUUID(), "Hologram"));
            Player me = Minecraft.getInstance().player;
            if (me != null) {
                entityData.set(DATA_PLAYER_MODE_CUSTOMISATION, me.getEntityData().get(DATA_PLAYER_MODE_CUSTOMISATION));
            }
            Legacies.data(this);
        }

        @Override
        public ResourceLocation getSkinTextureLocation() {
            var me = Minecraft.getInstance().player;
            return me != null ? me.getSkinTextureLocation() : super.getSkinTextureLocation();
        }

        @Override
        public String getModelName() {
            var me = Minecraft.getInstance().player;
            return me != null ? me.getModelName() : super.getModelName();
        }
    }

    /** A vertex consumer passing everything on, its colours darkened or tinted. */
    private static final class Tinted implements VertexConsumer {
        private final VertexConsumer out;
        private final float rk, gk, bk;

        Tinted(VertexConsumer out, float r, float g, float b) {
            this.out = out;
            this.rk = r;
            this.gk = g;
            this.bk = b;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            out.vertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            out.color((int) (r * rk), (int) (g * gk), (int) (b * bk), a);
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            out.uv(u, v);
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            out.overlayCoords(u, v);
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            out.uv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            out.normal(x, y, z);
            return this;
        }

        @Override
        public void endVertex() {
            out.endVertex();
        }

        @Override
        public void vertex(float x, float y, float z, float r, float g, float b, float a, float u, float v, int overlay, int light,
                           float nx, float ny, float nz) {
            out.vertex(x, y, z, r * rk, g * gk, b * bk, a, u, v, overlay, light, nx, ny, nz);
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {
            out.defaultColor((int) (r * rk), (int) (g * gk), (int) (b * bk), a);
        }

        @Override
        public void unsetDefaultColor() {
            out.unsetDefaultColor();
        }
    }
}
