package dev.beasts.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.beasts.Beasts;
import dev.beasts.entity.Personaje;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** Bell y la Reina: alas translúcidas, y la boca se abre con la voz. */
class PersonajeRenderer<T extends Personaje> extends GeoEntityRenderer<T> {
    PersonajeRenderer(EntityRendererProvider.Context c, String nombre, float talla, float sombra) {
        super(c, new DefaultedEntityGeoModel<T>(Beasts.id(nombre)) {
            private final java.util.Map<Integer, Vivo> vivos = new java.util.HashMap<>();

            @Override
            public void setCustomAnimations(T p, long id, AnimationState<T> estado) {
                if (p.tickCount < 2) vivos.remove(p.getId());
                vivos.computeIfAbsent(p.getId(), k -> new Vivo()).mueve(p, estado.getPartialTick(), n -> getBone(n).orElse(null));
                float l = Mth.lerp(estado.getPartialTick(), p.labioAntes, p.labio);
                getBone("boca").ifPresent(b -> {
                    b.setHidden(l < 0.06F);
                    b.setScaleY(0.25F + l * 1.1F);
                    b.setScaleX(1.1F - l * 0.3F);
                });
            }
        });
        shadowRadius = sombra;
        withScale(talla);
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public RenderType getRenderType(T p, ResourceLocation textura, MultiBufferSource buffer, float parcial) {
        return RenderType.entityTranslucent(textura);
    }

    @Override
    public void render(T p, float giro, float parcial, PoseStack pose, MultiBufferSource buffers, int luz) {
        float v = Mth.lerp(parcial, p.verAntes, p.ver);
        if (v < 0.02F) return;
        pose.pushPose();
        // GeckoLib solo gira a los seres vivos
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(parcial, p.yRotO, p.getYRot())));
        // al volar se tiende y se ladea, girando alrededor del pecho
        float alto = p.getEyeHeight() * 0.72F;
        pose.translate(0, alto, 0);
        pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(parcial, p.caeAntes, p.cae)));
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(parcial, p.ladeaAntes, p.ladea)));
        // sale de una línea de luz: primero alta y fina, luego se abre
        if (v != 1) pose.scale(v, 1 + (1 - v) * 0.7F, v);
        pose.translate(0, -alto, 0);
        super.render(p, giro, parcial, pose, buffers, luz);
        pose.popPose();
    }

    @Override
    protected int getBlockLightLevel(T p, BlockPos b) {
        return Math.max(14, super.getBlockLightLevel(p, b));
    }
}
