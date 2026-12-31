package dev.beasts.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.beasts.entity.FlechaDienteEntity;
import dev.beasts.item.Objetos;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Dibuja el modelo 3D del objeto, orientado como la trayectoria; la punta queda algo hundida. */
public class FlechaRenderer extends EntityRenderer<FlechaDienteEntity> {
    private static final float ESCALA = 0.7F;
    /** Altura de la punta en el modelo, en unidades. */
    private static final float PUNTA = 26.2F;

    public FlechaRenderer(EntityRendererProvider.Context c) {
        super(c);
    }

    @Override
    public void render(FlechaDienteEntity flecha, float yaw, float parcial, PoseStack pose, MultiBufferSource buffer, int luz) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(Mth.lerp(parcial, flecha.yRotO, flecha.getYRot()) - 90));
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(parcial, flecha.xRotO, flecha.getXRot())));
        float vibra = flecha.shakeTime - parcial;
        if (vibra > 0) pose.mulPose(Axis.ZP.rotationDegrees(-Mth.sin(vibra * 3) * vibra));
        pose.mulPose(Axis.ZP.rotationDegrees(-90));
        pose.scale(ESCALA, ESCALA, ESCALA);
        pose.translate(0, 0.2F / ESCALA - (PUNTA - 8) / 16, 0);
        net.minecraft.client.Minecraft.getInstance().getItemRenderer().renderStatic(new ItemStack(Objetos.FLECHA_DIENTE.get()),
                ItemDisplayContext.NONE, luz, OverlayTexture.NO_OVERLAY, pose, buffer, flecha.level(), flecha.getId());
        pose.popPose();
        super.render(flecha, yaw, parcial, pose, buffer, luz);
    }

    @Override
    public ResourceLocation getTextureLocation(FlechaDienteEntity flecha) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
