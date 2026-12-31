package dev.beasts.client;

import dev.beasts.Beasts;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.beasts.entity.BestiaEntity;
import dev.beasts.entity.OgroEntity;
import dev.beasts.entity.ReyHada;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public class BestiaRenderer<T extends BestiaEntity> extends GeoEntityRenderer<T> {
    private static final String[] FORMAS = {"forma_lanza", "forma_espinas", "forma_flor", "forma_maza", "forma_rueda"};
    static boolean pelicula;
    private final boolean translucido;

    public BestiaRenderer(EntityRendererProvider.Context contexto, String nombre, float sombra, boolean brilla) {
        this(contexto, nombre, sombra, brilla, 1);
    }

    public BestiaRenderer(EntityRendererProvider.Context contexto, String nombre, float sombra, boolean brilla, float escala) {
        super(contexto, new DefaultedEntityGeoModel<>(Beasts.id(nombre)));
        translucido = nombre.equals("reborn_king");
        withScale(escala);
        shadowRadius = sombra;
        if (brilla) addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    // Las membranas y las llamas tienen zonas transparentes.
    @Override
    public RenderType getRenderType(T entidad, ResourceLocation textura, MultiBufferSource buffer, float parcial) {
        return translucido ? RenderType.entityTranslucent(textura) : RenderType.entityCutoutNoCull(textura);
    }

    // El hada y el capullo tienen luz propia.
    @Override
    protected int getBlockLightLevel(T entidad, net.minecraft.core.BlockPos pos) {
        int luz = super.getBlockLightLevel(entidad, pos);
        return entidad instanceof ReyHada || entidad instanceof OgroEntity o && o.transformando() > 0 ? Math.max(luz, 14) : luz;
    }

    // Las formas de la lanza crecen y menguan en la propia animación; recién nacida aún no hay pose y se esconden. El ogro mengua dentro del capullo.
    @Override
    public void preRender(PoseStack pose, T entidad, BakedGeoModel modelo, MultiBufferSource buffers, VertexConsumer buffer, boolean otraPasada, float parcial, int luz, int overlay, int color) {
        super.preRender(pose, entidad, modelo, buffers, buffer, otraPasada, parcial, luz, overlay, color);
        if (entidad instanceof ReyHada hada) {
            boolean fuera = hada.tickCount < 10;
            for (int i = 1; i < FORMAS.length; i++) {
                getGeoModel().getBone(FORMAS[i]).ifPresent(h -> h.setHidden(fuera));
            }
        } else if (!otraPasada && entidad instanceof OgroEntity ogro && ogro.transformando() > 50) {
            float k = Math.max(0.05F, 1 - (ogro.transformando() + parcial - 50) / 50);
            pose.translate(0, (1 - k) * 2.6F, 0);
            pose.scale(k, k, k);
        }
    }

    // En las películas el jefe cae con sus colores, sin el tinte rojo del juego.
    @Override
    public int getPackedOverlay(T entidad, float u, float parcial) {
        return pelicula && entidad.isDeadOrDying() ? net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY : super.getPackedOverlay(entidad, u, parcial);
    }

    // La animación de muerte ya tumba el cuerpo.
    @Override
    protected float getDeathMaxRotation(T entidad) {
        return 0;
    }
}
