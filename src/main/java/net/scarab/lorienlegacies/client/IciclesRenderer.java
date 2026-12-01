package net.scarab.lorienlegacies.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.EvokerFangsModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.scarab.lorienlegacies.LorienLegacies;
import net.scarab.lorienlegacies.content.Icicles;

/** Glacen's icicles: drawn and animated exactly like evoker fangs, with the icicles texture. */
public class IciclesRenderer extends EntityRenderer<Icicles> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(LorienLegacies.MOD_ID, "textures/entity/icicles.png");
    private final EvokerFangsModel<Icicles> model;

    public IciclesRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new EvokerFangsModel<>(context.bakeLayer(ModelLayers.EVOKER_FANGS));
    }

    @Override
    public void render(Icicles icicles, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        float progress = icicles.animationProgress(partialTick);
        if (progress == 0.0F) {
            return;
        }
        float size = progress > 0.9F ? 2.0F * (1.0F - progress) / 0.1F : 2.0F;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(90.0F - icicles.getYRot()));
        pose.scale(-size, -size, size);
        pose.translate(0.0F, -0.626F, 0.0F);
        pose.scale(0.5F, 0.5F, 0.5F);
        model.setupAnim(icicles, progress, 0.0F, 0.0F, icicles.getYRot(), icicles.getXRot());
        model.renderToBuffer(pose, buffers.getBuffer(model.renderType(TEXTURE)), light, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
        pose.popPose();
        super.render(icicles, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(Icicles icicles) {
        return TEXTURE;
    }
}
