package dev.beasts.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.beasts.Beasts;
import dev.beasts.item.Armadura;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoArmorRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** Dibuja la armadura de Raigambre. Las alas solo salen si el peto lleva la membrana: plegadas en tierra, abiertas al volar. */
public final class ArmaduraRenderer extends GeoArmorRenderer<Armadura> {
    private ArmaduraRenderer() {
        super(new GeoModel<>() {
            @Override
            public ResourceLocation getModelResource(Armadura a) {
                return Beasts.id("geo/armor/raigambre.geo.json");
            }

            @Override
            public ResourceLocation getTextureResource(Armadura a) {
                return Beasts.id("textures/armor/raigambre.png");
            }

            @Override
            public ResourceLocation getAnimationResource(Armadura a) {
                return null;
            }
        });
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    public static GeoRenderProvider proveedor() {
        return new GeoRenderProvider() {
            private ArmaduraRenderer dibuja;

            @Override
            public <T extends LivingEntity> HumanoidModel<?> getGeoArmorRenderer(T quien, ItemStack s, EquipmentSlot sitio, HumanoidModel<T> base) {
                if (dibuja == null) dibuja = new ArmaduraRenderer();
                return dibuja;
            }
        };
    }

    // Las membranas dejan pasar la luz.
    @Override
    public RenderType getRenderType(Armadura a, ResourceLocation textura, MultiBufferSource buffer, float parcial) {
        return a.alada ? Brillo.membrana(textura) : RenderType.armorCutoutNoCull(textura);
    }

    // GeckoLib pide aquí el brillo de encantado: que le den el dorado.
    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int luz, int overlay, int color) {
        Brillo.empieza(getCurrentStack());
        super.renderToBuffer(pose, buffer, luz, overlay, color);
        Brillo.acaba();
    }

    @Override
    public void preRender(PoseStack pose, Armadura a, BakedGeoModel modelo, MultiBufferSource buffers, VertexConsumer buffer, boolean otra, float parcial, int luz, int overlay, int color) {
        super.preRender(pose, a, modelo, buffers, buffer, otra, parcial, luz, overlay, color);
        boolean lleva = a.alada && getCurrentSlot() == EquipmentSlot.CHEST;
        float[] v = lleva && getCurrentEntity() instanceof LivingEntity e ? Porte.alas(e, parcial) : new float[3];
        float abre = v[0], bate = v[1], lanzado = v[2];
        for (int s = 0; s < 2; s++) for (boolean baja : new boolean[]{false, true}) {
            float lado = s == 0 ? 1 : -1;
            // plegadas hacia atrás en tierra; abiertas al volar, y algo recogidas al lanzarse
            float giro = Mth.lerp(abre, baja ? 1.18F : 1.05F, (baja ? 0.32F : 0.14F) + lanzado * 0.45F) + bate * (baja ? 0.35F : 0.45F);
            float cae = Mth.lerp(abre, baja ? 0.1F : -0.42F, 0) + bate * (baja ? -0.6F : 0.9F);
            getGeoModel().getBone((baja ? "ala_baja_" : "ala_") + (s == 0 ? "d" : "i")).ifPresent(h -> {
                h.setHidden(!lleva);
                h.setRotY(-lado * giro);
                h.setRotZ(lado * cae);
            });
        }
    }
}
