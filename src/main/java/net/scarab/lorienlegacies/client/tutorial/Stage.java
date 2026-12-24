package net.scarab.lorienlegacies.client.tutorial;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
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

    final Legacy legacy;
    final ClientLevel level;
    private final List<Prop> props = new ArrayList<>();
    private final List<float[]> lava = new ArrayList<>();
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
        int rgb = legacy.color;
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
        for (Actor actor : actors) {
            actor.tick();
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
        blasts.removeIf(blast -> time - blast[0] > 12);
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
        // the solid things first: blocks, lava, the figure and the mobs
        for (Prop prop : props) {
            stage.pushPose();
            stage.translate(prop.x, prop.y, prop.z);
            float dark = prop.dark(partial);
            MultiBufferSource into = dark > 0.0F ? tinted(buffers, 1.0F - 0.8F * dark) : buffers;
            mc.getBlockRenderer().renderSingleBlock(prop.state, stage, into, light, OverlayTexture.NO_OVERLAY);
            stage.popPose();
        }
        if (!lava.isEmpty()) {
            drawLava(stage, buffers.getBuffer(RenderType.entitySolid(InventoryMenu.BLOCK_ATLAS)), light);
        }
        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
        boolean boxes = dispatcher.shouldRenderHitBoxes();
        boolean hideGui = mc.options.hideGui;
        dispatcher.setRenderShadow(false);
        dispatcher.setRenderHitBoxes(false);
        mc.options.hideGui = true; // no name over the figure
        try {
            for (Actor actor : actors) {
                if (!actor.shown) {
                    continue;
                }
                float dark = actor.dark(partial);
                MultiBufferSource into = dark > 0.0F ? tinted(buffers, 1.0F - 0.85F * dark) : buffers;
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
                glow(fx, pose, at, up, 6.0F * (1.2F - 0.4F * k), 1.0F * k, 0.55F * k, 0.18F * k);
            }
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
                billboardTexture(world, place, buffers, legacy.icon(), top, 1.2F * Hologram.SCALE, k);
            }
        }
        buffers.endBatch();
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
            if (left >= 1.5F) {
                heart(out, m, x, y, 52, a);
            } else if (left >= 0.5F) {
                heart(out, m, x, y, 61, a);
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

    /** Every vertex drawn into it darkened to {@code bright} (a body or a block burning to ash). */
    private static MultiBufferSource tinted(MultiBufferSource buffers, float bright) {
        return type -> new Tinted(buffers.getBuffer(type), bright);
    }

    // ================================================================== the parts

    /**
     * A block of the scene. It can burn as a fireball's blast makes blocks burn (piece 14): Lumen's flames on it a
     * while, then it crumbles into ash and leaves a little pile of it, or (the ground) it chars.
     */
    final class Prop {
        BlockState state;
        final float x, y, z;
        private int burnAt = -1;
        private int burnTicks;
        /** What it chars into; null: it burns away into ash. */
        @Nullable
        private BlockState charsInto;
        boolean gone;

        Prop(BlockState state, float x, float y, float z) {
            this.state = state;
            this.x = x;
            this.y = y;
            this.z = z;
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

        float dark(float partial) {
            if (burnAt < 0 || charsInto != null) {
                return 0.0F;
            }
            return Mth.clamp((time + partial - burnAt) / burnTicks, 0.0F, 1.0F);
        }

        void tick(Stage stage) {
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

        Vector3f centre() {
            return new Vector3f(x, y + entity.getBbHeight() * 0.55F, z);
        }

        Vector3f centre(float partial) {
            return new Vector3f(Mth.lerp(partial, xo, x), Mth.lerp(partial, yo, y) + entity.getBbHeight() * 0.55F, Mth.lerp(partial, zo, z));
        }

        float dark(float partial) {
            return Mth.lerp(partial, darkO, dark);
        }

        void tick() {
            float dx = x - xo, dz = z - zo;
            xo = x;
            yo = y;
            zo = z;
            entity.walkAnimation.update(Math.min(Mth.sqrt(dx * dx + dz * dz) * 4.0F, 1.0F), 0.4F);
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

    /** One bit of the hologram's fire, smoke or ash, moving in the scene's space. */
    private static final class Bit {
        static final int TONGUE = 0, EMBER = 1, SMOKE = 2, ASH = 3, FLAKE = 4, SPARK = 5;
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

    /** A vertex consumer passing everything on, its colours darkened. */
    private static final class Tinted implements VertexConsumer {
        private final VertexConsumer out;
        private final float bright;

        Tinted(VertexConsumer out, float bright) {
            this.out = out;
            this.bright = bright;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            out.vertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            out.color((int) (r * bright), (int) (g * bright), (int) (b * bright), a);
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
            out.vertex(x, y, z, r * bright, g * bright, b * bright, a, u, v, overlay, light, nx, ny, nz);
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {
            out.defaultColor((int) (r * bright), (int) (g * bright), (int) (b * bright), a);
        }

        @Override
        public void unsetDefaultColor() {
            out.unsetDefaultColor();
        }
    }
}
