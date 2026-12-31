package dev.beasts.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.beasts.Beasts;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;

/** El brillo de encantamiento de los objetos del mod es dorado. Los cinco tipos del juego, iguales salvo por la textura. */
public final class Brillo {
    private static final ResourceLocation OBJETO = Beasts.id("textures/misc/golden_glint_item.png"), CUERPO = Beasts.id("textures/misc/golden_glint_entity.png");
    /** Lo que se está dibujando ahora es del mod. Solo lo toca el hilo que dibuja. */
    private static boolean mio;

    private static final RenderType NORMAL = tipo("golden_glint", RenderStateShard.RENDERTYPE_GLINT_SHADER, OBJETO, RenderStateShard.GLINT_TEXTURING, false, false);
    private static final RenderType TRANSLUCIDO = tipo("golden_glint_translucent", RenderStateShard.RENDERTYPE_GLINT_TRANSLUCENT_SHADER, OBJETO, RenderStateShard.GLINT_TEXTURING, true, false);
    private static final RenderType ENTIDAD = tipo("golden_entity_glint", RenderStateShard.RENDERTYPE_ENTITY_GLINT_SHADER, CUERPO, RenderStateShard.ENTITY_GLINT_TEXTURING, true, false);
    private static final RenderType DIRECTO = tipo("golden_entity_glint_direct", RenderStateShard.RENDERTYPE_ENTITY_GLINT_DIRECT_SHADER, CUERPO, RenderStateShard.ENTITY_GLINT_TEXTURING, false, false);
    private static final RenderType ARMADURA = tipo("golden_armor_entity_glint", RenderStateShard.RENDERTYPE_ARMOR_ENTITY_GLINT_SHADER, CUERPO, RenderStateShard.ENTITY_GLINT_TEXTURING, false, true);
    private static final RenderType[] TODOS = {ARMADURA, NORMAL, TRANSLUCIDO, ENTIDAD, DIRECTO};

    private static final java.util.function.Function<ResourceLocation, RenderType> MEMBRANA = net.minecraft.Util.memoize(t -> RenderType.create("beasts_armor_translucent", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, true, true,
            RenderType.CompositeState.builder().setShaderState(RenderStateShard.RENDERTYPE_ENTITY_TRANSLUCENT_SHADER).setTextureState(new RenderStateShard.TextureStateShard(t, false, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY).setCullState(RenderStateShard.NO_CULL).setLightmapState(RenderStateShard.LIGHTMAP).setOverlayState(RenderStateShard.OVERLAY)
                    .setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING).createCompositeState(true)));

    private Brillo() {
    }

    private static RenderType tipo(String nombre, RenderStateShard.ShaderStateShard shader, ResourceLocation textura, RenderStateShard.TexturingStateShard mueve, boolean aparte, boolean encima) {
        var c = RenderType.CompositeState.builder().setShaderState(shader).setTextureState(new RenderStateShard.TextureStateShard(textura, true, false))
                .setWriteMaskState(RenderStateShard.COLOR_WRITE).setCullState(RenderStateShard.NO_CULL).setDepthTestState(RenderStateShard.EQUAL_DEPTH_TEST)
                .setTransparencyState(RenderStateShard.GLINT_TRANSPARENCY).setTexturingState(mueve);
        if (aparte) c.setOutputState(RenderStateShard.ITEM_ENTITY_TARGET);
        if (encima) c.setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING);
        return RenderType.create("beasts_" + nombre, DefaultVertexFormat.POSITION_TEX, VertexFormat.Mode.QUADS, 1536, c.createCompositeState(false));
    }

    /** Armadura que deja pasar la luz, a la misma profundidad que el brillo de armadura: con el tipo del juego no se pega. */
    static RenderType membrana(ResourceLocation textura) {
        return MEMBRANA.apply(textura);
    }

    static void registrar(IEventBus bus) {
        bus.addListener((RegisterRenderBuffersEvent e) -> {
            for (RenderType t : TODOS) e.registerRenderBuffer(t);
        });
    }

    public static void empieza(ItemStack s) {
        mio = !s.isEmpty() && s.hasFoil() && BuiltInRegistries.ITEM.getKey(s.getItem()).getNamespace().equals(Beasts.MODID);
    }

    public static void acaba() {
        mio = false;
    }

    /** Cambia el tipo morado por su dorado mientras se dibuja algo del mod. */
    public static RenderType cambia(RenderType de) {
        if (!mio) return de;
        return de == RenderType.GLINT ? NORMAL : de == RenderType.GLINT_TRANSLUCENT ? TRANSLUCIDO : de == RenderType.ENTITY_GLINT ? ENTIDAD
                : de == RenderType.ENTITY_GLINT_DIRECT ? DIRECTO : de == RenderType.ARMOR_ENTITY_GLINT ? ARMADURA : de;
    }

    /** A la vez que los del juego: antes del agua. */
    public static void vaciar(MultiBufferSource.BufferSource b) {
        for (RenderType t : TODOS) b.endBatch(t);
    }
}
