package net.scarab.lorienlegacies.client.fire;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.Util;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.scarab.lorienlegacies.LorienLegacies;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.function.Function;

/**
 * How Lumen's fire is drawn (piece 5): two shaders of the mod's own and their render types. Everything here
 * was made from scratch (tools/gen_fire.py paints the textures; the shaders are in shaders/core).
 * <ul>
 *   <li>{@link #fx} - flames, the fireball, smoke, ash, steam, the puddle: premultiplied colour, drawn with
 *   ONE, ONE_MINUS_SRC_ALPHA, so one blend makes a flame glow and smoke darken. Smooth (linear) sampling,
 *   no depth writing, both faces.</li>
 *   <li>{@link #body} - a mob burned by the fireball, drawn in its own skin by the ash shader: it chars to
 *   cracked ash, or (an iron golem) runs as molten iron.</li>
 * </ul>
 * Extends RenderType only to reach its protected building blocks; it is never made itself.
 */
public final class FireRender extends RenderType {
    public static final ResourceLocation SHEET = texture("fire_fx");
    /** The fire lying over a body burning with Human Fireball (BodyFire): a tile with no seam, wrapped and scrolled. */
    public static final ResourceLocation BODY_FIRE = texture("body_fire");
    public static final ResourceLocation PUDDLE = texture("puddle");
    public static final ResourceLocation PUDDLE_GLOW = texture("puddle_glow");
    private static final ResourceLocation ASH_SKIN = texture("ash_skin");
    private static final ResourceLocation ASH_EMBERS = texture("ash_embers");
    private static final ResourceLocation MOLTEN = texture("molten");

    /**
     * The sheet (fire_fx.png) is 1024 pixels square: its top-left quarter holds 8 x 8 cells of 64 pixels, its
     * right half the flowing flames (piece 7), 128 pixels each, four across, frame after frame.
     */
    private static final float SHEET_PX = 1024.0F;
    private static final int CELL_PX = 64;
    private static final int FLOW_PX = 128;
    private static final int FLOW_LEFT = 512;

    private static ShaderInstance fxShader;
    private static ShaderInstance bodyShader;

    private static final TransparencyStateShard PREMULTIPLIED = new TransparencyStateShard("lorienlegacies_premultiplied", () -> {
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
    }, () -> {
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
    });

    private static final Function<ResourceLocation, RenderType> FX = Util.memoize(texture -> create("lorienlegacies_fx",
            DefaultVertexFormat.POSITION_COLOR_TEX, VertexFormat.Mode.QUADS, 1 << 16, false, false,
            CompositeState.builder()
                    .setShaderState(new ShaderStateShard(() -> fxShader))
                    .setTextureState(new TextureStateShard(texture, true, false))
                    .setTransparencyState(PREMULTIPLIED)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .createCompositeState(false)));

    /**
     * As {@link #FX}, drawn over everything already drawn: the fire on the first-person hand, which is drawn in a pass
     * of its own (the world's depth cleared). Tested against the hand's depth, the hand cut each of the flat sheets of
     * flame along its edges, and the cuts showed as sharp nested triangles in the fire (the user, 23 Dec 2026: "a
     * weird triangle inside the fire").
     */
    private static final Function<ResourceLocation, RenderType> FX_OVER = Util.memoize(texture -> create("lorienlegacies_fx_over",
            DefaultVertexFormat.POSITION_COLOR_TEX, VertexFormat.Mode.QUADS, 1 << 16, false, false,
            CompositeState.builder()
                    .setShaderState(new ShaderStateShard(() -> fxShader))
                    .setTextureState(new TextureStateShard(texture, true, false))
                    .setTransparencyState(PREMULTIPLIED)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .createCompositeState(false)));

    private static final Function<ResourceLocation, RenderType> BODY = Util.memoize(skin -> create("lorienlegacies_burned_body",
            DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, true, false,
            CompositeState.builder()
                    .setShaderState(new ShaderStateShard(() -> bodyShader))
                    .setTextureState(new EmptyTextureStateShard(() -> {
                        RenderSystem.setShaderTexture(0, skin);
                        RenderSystem.setShaderTexture(3, ASH_SKIN);
                        RenderSystem.setShaderTexture(4, ASH_EMBERS);
                        RenderSystem.setShaderTexture(5, MOLTEN);
                    }, () -> {
                    }))
                    .setTransparencyState(NO_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .createCompositeState(true)));

    private FireRender(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort,
                       Runnable setup, Runnable clear) {
        super(name, format, mode, size, crumbling, sort, setup, clear);
    }

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(LorienLegacies.MOD_ID, "textures/effect/" + name + ".png");
    }

    public static void registerShaders(CoreShaderRegistrationCallback.RegistrationContext context) throws IOException {
        context.register(new ResourceLocation(LorienLegacies.MOD_ID, "fx"), DefaultVertexFormat.POSITION_COLOR_TEX, shader -> fxShader = shader);
        context.register(new ResourceLocation(LorienLegacies.MOD_ID, "ash"), DefaultVertexFormat.NEW_ENTITY, shader -> bodyShader = shader);
    }

    /** Fire, smoke and the like, sampled from {@code texture}. */
    public static RenderType fx(ResourceLocation texture) {
        return FX.apply(texture);
    }

    /** As {@link #fx}, drawn over everything already drawn (the first-person hand's pass only). */
    public static RenderType fxOver(ResourceLocation texture) {
        return FX_OVER.apply(texture);
    }

    /** A burned body in its own skin. */
    public static RenderType body(ResourceLocation skin) {
        return BODY.apply(skin);
    }

    // ------------------------------------------------------------------ quads

    /**
     * One quad on the sheet: centre {@code c}, half-extents along {@code side} and {@code up} (already scaled),
     * the cell at column {@code col}, row {@code row}; colour premultiplied (r, g, b light, a cover).
     * The cell's bottom edge is at {@code c - up}, its top at {@code c + up}.
     */
    public static void cell(VertexConsumer out, Matrix4f pose, Vector3f c, Vector3f side, Vector3f up, int col, int row,
                            float r, float g, float b, float a) {
        region(out, pose, c, side, up, col * CELL_PX, row * CELL_PX, CELL_PX, r, g, b, a);
    }

    /**
     * One quad showing flowing-flame frame {@code frame} (Flames.BALL_FLAME, Flames.MANTLE, in the sheet's right half;
     * Flames.BLAZE, frames 32 and on, in its bottom-left quarter); as {@link #cell}.
     */
    public static void flow(VertexConsumer out, Matrix4f pose, Vector3f c, Vector3f side, Vector3f up, int frame,
                            float r, float g, float b, float a) {
        if (frame >= Flames.BLAZE) {
            int f = frame - Flames.BLAZE;
            region(out, pose, c, side, up, (f % 4) * FLOW_PX, 512 + (f / 4) * FLOW_PX, FLOW_PX, r, g, b, a);
            return;
        }
        region(out, pose, c, side, up, FLOW_LEFT + (frame % 4) * FLOW_PX, (frame / 4) * FLOW_PX, FLOW_PX, r, g, b, a);
    }

    private static void region(VertexConsumer out, Matrix4f pose, Vector3f c, Vector3f side, Vector3f up, int x, int y, int size,
                               float r, float g, float b, float a) {
        float inset = 0.5F / SHEET_PX;
        quad(out, pose, c, side, up, x / SHEET_PX + inset, y / SHEET_PX + inset, (x + size) / SHEET_PX - inset,
                (y + size) / SHEET_PX - inset, r, g, b, a);
    }

    /** One quad over the texture's {@code u0..u1, v0..v1} (v0 at the top edge, c + up). */
    public static void quad(VertexConsumer out, Matrix4f pose, Vector3f c, Vector3f side, Vector3f up,
                            float u0, float v0, float u1, float v1, float r, float g, float b, float a) {
        vertex(out, pose, c.x - side.x - up.x, c.y - side.y - up.y, c.z - side.z - up.z, u0, v1, r, g, b, a);
        vertex(out, pose, c.x + side.x - up.x, c.y + side.y - up.y, c.z + side.z - up.z, u1, v1, r, g, b, a);
        vertex(out, pose, c.x + side.x + up.x, c.y + side.y + up.y, c.z + side.z + up.z, u1, v0, r, g, b, a);
        vertex(out, pose, c.x - side.x + up.x, c.y - side.y + up.y, c.z - side.z + up.z, u0, v0, r, g, b, a);
    }

    /** One corner: {@code pose} takes it to the camera's space; colour premultiplied (also Glacen's ice, client.ice). */
    public static void vertex(VertexConsumer out, Matrix4f pose, float x, float y, float z, float u, float v,
                               float r, float g, float b, float a) {
        out.vertex(pose, x, y, z).color(clamp(r), clamp(g), clamp(b), clamp(a)).uv(u, v).endVertex();
    }

    private static float clamp(float v) {
        return v < 0.0F ? 0.0F : Math.min(v, 1.0F);
    }
}
