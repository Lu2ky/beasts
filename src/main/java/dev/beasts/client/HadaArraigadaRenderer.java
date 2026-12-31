package dev.beasts.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.beasts.Beasts;
import dev.beasts.entity.HadaArraigada;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import net.minecraft.core.BlockPos;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** El mismo cuerpo con dos pinturas: ceniza, o corteza viva con flores en el pelo. */
class HadaArraigadaRenderer extends GeoEntityRenderer<HadaArraigada> {
    private static final ResourceLocation MUERTA = Beasts.id("textures/entity/rooted_fairy.png"), VIVA = Beasts.id("textures/entity/rooted_fairy_alive.png");

    HadaArraigadaRenderer(EntityRendererProvider.Context c) {
        super(c, new DefaultedEntityGeoModel<HadaArraigada>(Beasts.id("rooted_fairy")) {
            @Override
            public ResourceLocation getTextureResource(HadaArraigada h) {
                return h.viva() ? VIVA : MUERTA;
            }

            // Sigue con la mirada a quien tenga cerca, encima de lo que haga la animación.
            @Override
            public void setCustomAnimations(HadaArraigada h, long id, AnimationState<HadaArraigada> estado) {
                if (!h.despierta() || h.isDeadOrDying()) return;
                var d = estado.getData(DataTickets.ENTITY_MODEL_DATA);
                getBone("cabeza").ifPresent(b -> {
                    b.setRotY(b.getRotY() + d.netHeadYaw() * Mth.DEG_TO_RAD * 0.8F);
                    b.setRotX(b.getRotX() + d.headPitch() * Mth.DEG_TO_RAD * 0.8F);
                });
            }
        });
        shadowRadius = 0;
        withScale(0.55F);
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public RenderType getRenderType(HadaArraigada h, ResourceLocation textura, MultiBufferSource buffer, float parcial) {
        return RenderType.entityCutoutNoCull(textura);
    }

    @Override
    public void preRender(PoseStack pose, HadaArraigada h, BakedGeoModel modelo, MultiBufferSource buffers, VertexConsumer buffer, boolean otraPasada, float parcial, int luz, int overlay, int color) {
        super.preRender(pose, h, modelo, buffers, buffer, otraPasada, parcial, luz, overlay, color);
        getGeoModel().getBone("flores").ifPresent(b -> b.setHidden(!h.viva()));
        getGeoModel().getBone("flores_cuerpo").ifPresent(b -> b.setHidden(!h.viva()));
    }

    /** Está metida en un tronco: la luz que le toca es la del aire de delante, no la de dentro de la madera. */
    private static BlockPos delante(HadaArraigada h) {
        return BlockPos.containing(h.position().add(net.minecraft.world.phys.Vec3.directionFromRotation(0, h.getYRot()).scale(1.3)).add(0, 1.4, 0));
    }

    @Override
    protected int getSkyLightLevel(HadaArraigada h, BlockPos p) {
        return Math.max(super.getSkyLightLevel(h, p), super.getSkyLightLevel(h, delante(h)));
    }

    @Override
    protected int getBlockLightLevel(HadaArraigada h, BlockPos p) {
        int luz = Math.max(super.getBlockLightLevel(h, p), super.getBlockLightLevel(h, delante(h)));
        // en flor, la savia le alumbra la cara
        return h.viva() ? Math.max(luz, 13) : luz;
    }

    @Override
    protected float getDeathMaxRotation(HadaArraigada h) {
        return 0;
    }
}
