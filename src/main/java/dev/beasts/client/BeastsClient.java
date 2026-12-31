package dev.beasts.client;

import dev.beasts.Beasts;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = Beasts.MODID, dist = Dist.CLIENT)
public class BeastsClient {
    public BeastsClient(IEventBus bus) {
        bus.addListener((EntityRenderersEvent.RegisterRenderers e) -> {
            e.registerEntityRenderer(Beasts.FLECHA.get(), FlechaRenderer::new);
            e.registerEntityRenderer(Beasts.PROYECTIL.get(), ArbolRenderers.DeProyectil::new);
            e.registerEntityRenderer(Beasts.FLOR.get(), ArbolRenderers.DeFlor::new);
            e.registerEntityRenderer(Beasts.ESCENA.get(), ArbolRenderers.DeEscena::new);
            e.registerEntityRenderer(Beasts.RAIZ.get(), ArbolRenderers.DeRaiz::new);
            e.registerEntityRenderer(Beasts.CAZADOR.get(), c -> new BestiaRenderer<>(c, "ogre_hunter", 0.9F, true, 0.55F));
            e.registerEntityRenderer(Beasts.BRUJO.get(), c -> new BestiaRenderer<>(c, "ogre_shaman", 0.9F, true, 0.55F));
            e.registerEntityRenderer(Beasts.GUARDIA.get(), c -> new BestiaRenderer<>(c, "ogre_royal_guard", 1.2F, true, 0.68F));
            e.registerEntityRenderer(Beasts.CRIA.get(), c -> new BestiaRenderer<>(c, "ogre_child", 0.45F, true, 0.28F));
            e.registerEntityRenderer(Beasts.JABALI.get(), c -> new BestiaRenderer<>(c, "war_boar", 0.8F, true, 0.95F));
            e.registerEntityRenderer(Beasts.HADA_ARRAIGADA.get(), HadaArraigadaRenderer::new);
            e.registerEntityRenderer(Beasts.BELL.get(), c -> new PersonajeRenderer<>(c, "bell", 0.27F, 0.17F));
            e.registerEntityRenderer(Beasts.REINA.get(), c -> new PersonajeRenderer<>(c, "fairy_queen", 0.62F, 0));
            e.registerEntityRenderer(Beasts.REY_HADA.get(), c -> new BestiaRenderer<>(c, "reborn_king", 0.5F, true, 0.55F));
            e.registerEntityRenderer(Beasts.OGRO.get(), c -> new BestiaRenderer<>(c, "ogre_king", 2.0F, true));
            e.registerEntityRenderer(Beasts.DRAGON.get(), c -> new BestiaRenderer<>(c, "dragon", 2.5F, true));
        });
        bus.addListener((RegisterParticleProvidersEvent e) -> {
            e.registerSpriteSet(Beasts.PETALO.get(), s -> ArbolRenderers.mota(s, 0.13F, 26, 0.04F));
            e.registerSpriteSet(Beasts.DESTELLO.get(), s -> ArbolRenderers.mota(s, 0.12F, 12, 0));
            e.registerSpriteSet(Beasts.ESPORA.get(), s -> ArbolRenderers.mota(s, 0.3F, 34, -0.01F));
            e.registerSpriteSet(Beasts.HOJILLA.get(), s -> ArbolRenderers.mota(s, 0.11F, 110, 0.05F));
        });
        // la hierba de ceniza, cuando revive, toma el verde del bioma como la de siempre
        bus.addListener((net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block e) -> e.register((s, n, p, i) -> i != 0 || !s.getValue(dev.beasts.mundo.Ceniza.VIVA) ? -1
                : n == null || p == null ? net.minecraft.world.level.GrassColor.getDefaultColor() : net.minecraft.client.renderer.BiomeColors.getAverageGrassColor(n, p), dev.beasts.mundo.Ceniza.HIERBA.get(), dev.beasts.mundo.Ceniza.PLANTA.get()));
        // los tallos de los pétalos, igual que en el juego
        bus.addListener((net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block e) -> e.register((s, n, p, i) -> i == 0 || n == null || p == null ? -1 : net.minecraft.client.renderer.BiomeColors.getAverageGrassColor(n, p), dev.beasts.mundo.Ceniza.CAPA.get()));
        bus.addListener((ModelEvent.RegisterAdditional e) -> Obra.modelos().forEach(e::register));
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent e) -> Obra.dibujar(e));
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeCameraAngles e) -> Obra.camara(e));
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeFov e) -> Obra.zoom(e));
        if (!net.neoforged.fml.loading.FMLEnvironment.production) banco();
        Porte.registrar();
        Teclas.registrar(bus);
        Brillo.registrar(bus);
        CieloMuerto.registrar();
        Silencio.registrar();
        MusicaJefe.registrar();
        MusicaBosque.registrar();
        Cinematica.registrar();
        EscenaBell.registrar();
    }

    /** Las herramientas de prueba (src/dev), si están: en el jar publicado no van. */
    private static void banco() {
        try {
            Class.forName("dev.beasts.client.Banco").getDeclaredMethod("registrar").invoke(null);
        } catch (ClassNotFoundException e) {
            // jar limpio
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
