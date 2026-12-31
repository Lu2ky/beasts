package dev.beasts.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.beasts.Beasts;
import dev.beasts.item.MesaAfilado;
import dev.beasts.item.Objetos;
import dev.beasts.red.Red;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Quaternionf;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * También el hacha (0 mango, 1 bisel con la lima, 2 asentado en la piedra) y el pico (0 mango, 1 las dos puntas en la muela, 2 temple).
 * El personaje reconstruye la espada sobre la mesa con sus herramientas.
 * Las posiciones son "de mesa": bloques dentro del bloque, con el personaje en z negativa mirando a +z.
 */
public final class Obra {
    private static final String[] PARTES = {"grip", "guard", "blade"}, PARTES_UTIL = {"grip", "neck", "head"};
    private static final String[] MATERIALES = {"wooden", "stone", "iron", "copper", "golden", "diamond", "netherite"};
    private static final String[] UTILES = {"bucket", "stone", "vise", "grindstone", "hammer", "file"};
    private static final float[] CENTRO_ESPADA = {1, 6.6F, 17}, CENTRO_UTIL = {3, 13.6F, 18};
    private final float[] CENTRO;
    private final float MEDIO;
    /** 0 espada, 1 hacha, 2 pico. */
    private final int tipo;
    private final String[] partes;
    private static final float ESCALA = 0.6F;
    private static final Vec3 ESPADA = new Vec3(0.5, 1.1, 0.16);

    private static Obra activa;

    private final String material;
    private final BlockPos mesa;
    private NativeImage vieja;
    private final boolean[] nueva = new boolean[3];
    private int parte = -1;
    private int t;
    private int antes;
    private int reloj;
    private long ultimoCuadro;
    private float dt;
    private Vec3 mazoVisto, limaVista, baldeVisto;
    private final List<Chispa> chispas = new ArrayList<>();

    private static final class Chispa {
        Vec3 pos, vel;
        float vida;
    }
    private boolean exito;
    private CameraType camara;
    private Vec3 manoDerecha = ESPADA;
    private Vec3 manoIzquierda = ESPADA;

    Obra(ItemStack espada, BlockPos mesa) {
        this.mesa = mesa;
        material = Objetos.materialDe(espada);
        tipo = Objetos.tipo(espada);
        partes = tipo == 0 ? PARTES : PARTES_UTIL;
        CENTRO = tipo == 0 ? CENTRO_ESPADA : CENTRO_UTIL;
        MEDIO = tipo == 0 ? 12.5F : 10;
        if (!material.equals("copper")) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(espada.getItem());
            try (var flujo = Minecraft.getInstance().getResourceManager().open(id.withPath("textures/item/" + id.getPath() + ".png"))) {
                vieja = NativeImage.read(flujo);
            } catch (IOException e) {
                vieja = null;
            }
        }
    }

    static List<ModelResourceLocation> modelos() {
        List<ModelResourceLocation> m = new ArrayList<>();
        for (String mat : MATERIALES) for (String p : PARTES) m.add(modelo("item/parts/sharpened_" + mat + "_sword_" + p));
        for (String mat : MATERIALES) if (!mat.equals("copper")) for (String p : PARTES_UTIL) for (String u : new String[]{"sharpened_" + mat + "_axe_", "sharpened_" + mat + "_pickaxe_"}) m.add(modelo("item/parts/" + u + p));
        for (String p : PARTES) m.add(modelo("item/parts/copper_sword_" + p));
        for (String u : UTILES) m.add(modelo("item/tools/" + u));
        return m;
    }

    private static ModelResourceLocation modelo(String ruta) {
        return ModelResourceLocation.standalone(Beasts.id(ruta));
    }

    // ---------- estado ----------

    void empezar(int cual, boolean bien) {
        parte = cual;
        exito = bien;
        t = 0;
        antes = 0;
        ultimoCuadro = 0;
        activa = this;
        var mc = Minecraft.getInstance();
        if (camara == null) camara = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.options.hideGui = true;
        mirar();
        calcularManos(0);
    }

    // En primera persona: el personaje mira hacia abajo, a la espada.
    private void mirar() {
        var jugador = Minecraft.getInstance().player;
        var estado = jugador.level().getBlockState(mesa);
        if (!estado.hasProperty(MesaAfilado.FACING)) return;
        float giro = estado.getValue(MesaAfilado.FACING).getOpposite().toYRot();
        jugador.setYRot(giro);
        jugador.yRotO = giro;
        jugador.setYHeadRot(giro);
        jugador.yHeadRotO = giro;
        jugador.setYBodyRot(giro);
        jugador.yBodyRotO = giro;
        jugador.setXRot(33);
        jugador.xRotO = 33;
    }

    private void descansar() {
        var mc = Minecraft.getInstance();
        if (camara != null) mc.options.setCameraType(camara);
        camara = null;
        mc.options.hideGui = false;
        if (mc.player != null) mc.player.setXRot(25);
        activa = null;
        if (mc.getConnection() != null) PacketDistributor.sendToServer(new Red.Resultado(mesa, Red.CIERRA));
    }

    void cerrar() {
        parte = -1;
        descansar();
    }

    boolean ocupado() {
        return parte >= 0;
    }

    int tiempo() {
        return t;
    }

    int parte() {
        return parte;
    }

    Component titulo() {
        if (tipo > 0) return Component.translatable(exito ? "afilado.beasts.obra" + tipo + "_" + parte : "afilado.beasts.partida" + tipo);
        return Component.translatable(exito ? "afilado.beasts.cambiando_" + PARTES[parte] : "afilado.beasts.partida");
    }

    public static boolean trabajando(LivingEntity quien) {
        return activa != null && quien == Minecraft.getInstance().player && activa.parte >= 0;
    }

    private static int duracion(int parte) {
        return parte == 2 ? 92 : 80;
    }

    // ---------- tiempo, sonido y partículas ----------

    private void sonar(SoundEvent s, float tono, float volumen) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, tono, volumen));
    }

    private Vec3 alMundo(Vec3 p) {
        var estado = Minecraft.getInstance().level.getBlockState(mesa);
        float y = estado.hasProperty(MesaAfilado.FACING) ? estado.getValue(MesaAfilado.FACING).toYRot() - 180 : 0;
        Vec3 r = p.subtract(0.5, 0, 0.5).yRot((float) Math.toRadians(-y));
        return Vec3.atLowerCornerOf(mesa).add(r.x + 0.5, r.y, r.z + 0.5);
    }

    private void particulas(ParticleOptions tipo, Vec3 donde, int cuantas, double fuerza, double arriba) {
        var nivel = Minecraft.getInstance().level;
        Vec3 w = alMundo(donde);
        var azar = nivel.random;
        for (int i = 0; i < cuantas; i++) {
            nivel.addParticle(tipo, w.x, w.y, w.z, (azar.nextDouble() - 0.5) * fuerza, azar.nextDouble() * arriba, (azar.nextDouble() - 0.5) * fuerza);
        }
    }

    private void chispazo(Vec3 donde, int cuantas) {
        var azar = Minecraft.getInstance().level.random;
        for (int i = 0; i < cuantas; i++) {
            Chispa c = new Chispa();
            c.pos = donde;
            c.vel = new Vec3((azar.nextDouble() - 0.5) * 1.4, 0.3 + azar.nextDouble() * 0.9, (azar.nextDouble() - 0.7) * 0.9);
            c.vida = 0.15F + azar.nextFloat() * 0.3F;
            chispas.add(c);
        }
    }

    /** Trazos finos que caen: las chispas de Minecraft, tan cerca de la cámara, se ven enormes. */
    private void dibujarChispas(PoseStack pose, VertexConsumer v) {
        chispas.removeIf(c -> (c.vida -= dt) <= 0);
        var m = pose.last().pose();
        for (Chispa c : chispas) {
            c.vel = c.vel.add(0, -3.5 * dt, 0);
            c.pos = c.pos.add(c.vel.scale(dt));
            Vec3 cola = c.pos.subtract(c.vel.scale(0.035));
            for (Vec3 lado : new Vec3[]{new Vec3(0.004, 0, 0), new Vec3(0, 0.004, 0)}) {
                punto(v, m, c.pos.add(lado), 255, 240, 170);
                punto(v, m, c.pos.subtract(lado), 255, 240, 170);
                punto(v, m, cola.subtract(lado), 255, 120, 20);
                punto(v, m, cola.add(lado), 255, 120, 20);
            }
        }
    }

    private static void punto(VertexConsumer v, org.joml.Matrix4f m, Vec3 p, int r, int g, int b) {
        v.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(r, g, b, 255);
    }

    private Vec3 centroDe(int p) {
        return ESPADA.add((CENTRO[p] - MEDIO) / 16 * ESCALA, 0, 0);
    }

    void tick() {
        if (parte < 0) return;
        mirar();
        antes = t;
        // La escena avanza a 30 pasos por segundo; el dibujo interpola entre ellos.
        int pasos = ++reloj % 2 == 0 ? 2 : 1;
        for (int i = 0; i < pasos && parte >= 0; i++) paso();
    }

    private float ahora(float parcial) {
        return Mth.lerp(parcial, antes, t);
    }

    private void paso() {
        t++;
        // Minijuego fallado: un mal golpe: la herramienta rebota y se gasta, pero aguanta.
        if (!exito) {
            if (t == 16) {
                sonar(SoundEvents.ANVIL_LAND, 0.8F, 0.7F);
                sonar(SoundEvents.SHIELD_BLOCK, 0.7F, 0.8F);
                for (int p = 0; p < 3; p++) chispazo(centroDe(p), 20);
            }
            if (t >= 46) {
                java.util.Arrays.fill(nueva, false);
                terminarEscena();
            }
            return;
        }
        if (parte == 0 && (t == 16 || t == 24 || t == 32)) {
            sonar(SoundEvents.ANVIL_LAND, 1.7F, 0.25F);
            chispazo(centroDe(0), 12);
        } else if (tipo > 0 && parte > 0) {
            trabajoUtil();
        } else if (parte == 1 && t >= 12 && t < 38) {
            if (t % 6 == 0) sonar(SoundEvents.GRINDSTONE_USE, 1.8F, 0.3F);
            chispazo(centroDe(1).add(0, 0.05, 0), 2);
        } else if (parte == 2) {
            if (t >= 30 && t < 58) {
                if (t % 9 == 0) sonar(SoundEvents.GRINDSTONE_USE, 1.1F, 0.5F);
                chispazo(new Vec3(0.74, 1.14, 0.3), 12);
            }
            if (t == 66) sonar(SoundEvents.FIRE_EXTINGUISH, 1.2F, 0.6F);
            if (t >= 66 && t < 76) particulas(ParticleTypes.WHITE_SMOKE, new Vec3(0.82, 1.12, 0.2), 1, 0.02, 0.03);
        }
        if (t == 36 && parte != 2) sonar(SoundEvents.ITEM_FRAME_REMOVE_ITEM, 0.8F, 1);
        if (t == (parte == 2 ? 82 : 66)) {
            if (exito) {
                sonar(SoundEvents.ANVIL_USE, 1.3F, 0.6F);
                chispazo(centroDe(parte), 28);
            } else {
                sonar(SoundEvents.ITEM_BREAK, 0.8F, 0.7F);
                particulas(ParticleTypes.SMOKE, centroDe(parte), 5, 0.03, 0.03);
            }
        }
        if (t >= duracion(parte)) {
            nueva[parte] = true;
            terminarEscena();
        }
    }

    /** Sonido, chispas y vapor del hacha y del pico. */
    private void trabajoUtil() {
        if (tipo == 1 && parte == 1 && t >= 12 && t < 40) {
            if (t % 7 == 0) sonar(SoundEvents.GRINDSTONE_USE, 1.8F, 0.3F);
            chispazo(centroDe(2).add(-0.02, 0.04, -0.06 + lima(t)), 2);
        } else if (tipo == 1 && parte == 2 && t >= 30 && t < 64) {
            if (t % 11 == 0) sonar(SoundEvents.GRINDSTONE_USE, 1.45F, 0.35F);
            if (t % 6 == 0) particulas(ParticleTypes.SPLASH, PIEDRA, 1, 0.05, 0.05);
        } else if (tipo == 2 && parte == 1 && (t >= 11 && t < 21 || t >= 26 && t < 37)) {
            if (t % 5 == 0) sonar(SoundEvents.GRINDSTONE_USE, 1.2F, 0.45F);
            chispazo(new Vec3(0.74, 1.2, 0.34), 9);
        } else if (tipo == 2 && parte == 2) {
            if (t >= 22 && t < 50 && t % 3 == 0) chispazo(centroDe(2).add(movimiento(t)), 2);
            if (t == 52 || t == 66) sonar(SoundEvents.FIRE_EXTINGUISH, t == 52 ? 1.1F : 1.3F, 0.6F);
            if (t >= 52 && t < 58 || t >= 66 && t < 73) particulas(ParticleTypes.WHITE_SMOKE, new Vec3(0.84, 1.14, 0.2), 1, 0.02, 0.03);
        }
    }

    /** La piedra plana de la mesa, a la derecha del personaje. */
    private static final Vec3 PIEDRA = new Vec3(4.5 / 16, 0.95, 4.5 / 16);

    /** El vaivén de la lima por la curva del filo. */
    private static float lima(float a) {
        return Mth.sin((a - 12) * 0.5F) * 0.07F;
    }

    /** Hacia dónde lleva el personaje el hacha o el pico enteros. */
    private Vec3 movimiento(float a) {
        if (!exito || parte < 1) return Vec3.ZERO;
        if (tipo == 1) {
            if (parte == 1) return new Vec3(0, 0.05, 0).scale(suave(tramo(a, 4, 12)) - suave(tramo(a, 38, 46)));
            // la cabeza sobre la piedra, en círculos
            float va = suave(tramo(a, 24, 34)) - suave(tramo(a, 64, 76));
            Vec3 hasta = PIEDRA.add(0, 0.05, 0).subtract(centroDe(2));
            return hasta.scale(va).add(Math.cos(a * 0.42) * 0.07 * va, Math.sin(tramo(a, 24, 34) * Math.PI) * 0.12 + Math.sin(tramo(a, 64, 76) * Math.PI) * 0.12, Math.sin(a * 0.42) * 0.05 * va);
        }
        if (parte == 1) {
            float va = suave(tramo(a, 3, 10)) - suave(tramo(a, 37, 45)), aparta = Mth.sin(tramo(a, 20, 27) * Mth.PI) * 0.12F;
            return new Vec3(-0.06, 0.16, 0.02 - aparta).scale(va).add(Mth.sin(a * 0.8F) * 0.012 * va, 0, 0);
        }
        // dos zambullidas, una por punta
        float moja = suave(tramo(a, 46, 52)) - suave(tramo(a, 56, 61)) + suave(tramo(a, 62, 67)) - suave(tramo(a, 72, 80));
        float arriba = suave(tramo(a, 38, 46)) - suave(tramo(a, 76, 86));
        return new Vec3(0.02 * arriba, 0.26 * arriba - 0.12 * moja, 0.04 * arriba);
    }

    /** El pico gira sobre su mango para cambiar de punta. */
    private float vuelta(float a) {
        if (tipo != 2 || !exito) return 0;
        if (parte == 1) return 180 * (suave(tramo(a, 20, 27)) - suave(tramo(a, 38, 45)));
        return parte == 2 ? 75 * (suave(tramo(a, 40, 47)) - suave(tramo(a, 76, 86))) + 180 * suave(tramo(a, 56, 62)) * (1 - tramo(a, 86, 87)) : 0;
    }

    private void terminarEscena() {
        parte = -1;
        var mc = Minecraft.getInstance();
        if (camara != null) mc.options.setCameraType(camara);
        mc.options.hideGui = false;
    }

    // ---------- manos ----------

    /** Fracción del camino que se recorre en este fotograma, igual a 60 que a 240 imágenes por segundo. */
    private float mezcla(float rapidez) {
        return 1 - (float) Math.exp(-rapidez * dt);
    }

    private static float tramo(float t, float desde, float hasta) {
        return Mth.clamp((t - desde) / (hasta - desde), 0, 1);
    }

    private static float suave(float v) {
        return v * v * (3 - 2 * v);
    }

    /** Altura del martillo sobre lo que golpea. */
    private static float alzada(float a) {
        if (a >= 10 && a < 34) {
            float c = Mth.positiveModulo(a - 16, 8F) / 8;
            return a < 16 ? suave(tramo(a, 10, 14)) * (1 - tramo(a, 14, 16)) : c < 0.75F ? suave(c / 0.75F) : 1 - (c - 0.75F) * (c - 0.75F) * 16;
        }
        if (a >= 58 && a < 74) return a < 62 ? suave(tramo(a, 58, 62)) : 1 - tramo(a, 62, 66) * tramo(a, 62, 66);
        return 0;
    }

    private float vaiven(float a) {
        return parte == 2 && a >= 30 && a < 58 ? Mth.sin((a - 30) * 0.45F) * 0.09F : 0;
    }

    private void calcularManos(float a) {
        Vec3 mango = centroDe(0), guarda = centroDe(1);
        manoIzquierda = centroDe(2).add(0, 0.03, 0);
        if (!exito && parte >= 0) {
            float susto = suave(tramo(a, 16, 26));
            manoDerecha = mango.add(-0.04 - 0.2 * susto, 0.12 + (1 - tramo(a, 10, 16)) * 0.35 + 0.15 * susto, -0.03 - 0.15 * susto);
            manoIzquierda = manoIzquierda.add(0.2 * susto, 0.15 * susto, -0.15 * susto);
            return;
        }
        if (tipo > 0 && parte > 0) {
            Vec3 lleva = movimiento(a);
            boolean clava = parte == 1 && a >= 46;
            if (tipo == 1 && parte == 1 && !clava) {
                manoDerecha = centroDe(2).add(-0.09, 0.1, -0.12 + lima(a));
                manoIzquierda = mango.add(0.12, 0.05, -0.02);
                return;
            }
            manoDerecha = clava ? guarda.add(-0.05, 0.12 + alzada(a) * 0.35, -0.03) : mango.add(lleva).add(0, 0.05, -0.02);
            manoIzquierda = clava ? guarda.add(0.1, 0.08 + 0.4 * (1 - suave(tramo(a, 48, 64))), 0) : guarda.add(lleva).add(-0.02, 0.06, 0);
            return;
        }
        if (parte == 0) {
            manoDerecha = mango.add(-0.04, 0.12 + alzada(a) * 0.35, -0.03);
            if (a >= 36 && a < 62) manoIzquierda = mango.add(-0.45 * (1 - suave(tramo(a, 48, 62))), 0.08, 0);
        } else if (parte == 1) {
            manoDerecha = a < 40 ? guarda.add(Mth.sin(a * 0.7F) * 0.09, 0.1, -0.04) : guarda.add(-0.05, 0.12 + alzada(a) * 0.35, -0.03);
            if (a >= 46 && a < 66) manoIzquierda = guarda.add(0, 0.08 + 0.4 * (1 - suave(tramo(a, 48, 64))), 0);
        } else {
            float muela = suave(tramo(a, 20, 30)) - suave(tramo(a, 58, 64));
            float temple = suave(tramo(a, 56, 66)) - suave(tramo(a, 76, 86));
            Vec3 paso = new Vec3(vaiven(a), muela * 0.1, muela * 0.1);
            manoDerecha = mango.add(paso).add(0, temple * 0.18, 0);
            manoIzquierda = centroDe(2).add(paso).add(-0.08, 0.04 - temple * 0.08, 0);
        }
    }

    // ---------- cámara ----------

    private float foco;
    private float cabeceo;

    /** La mirada acompaña a la pieza que se está trabajando y da un respingo en cada golpe. */
    static void camara(ViewportEvent.ComputeCameraAngles e) {
        Obra o = activa;
        if (o == null || o.parte < 0) return;
        float a = o.ahora((float) e.getPartialTick());
        double x = o.centroDe(o.parte).x;
        if (o.tipo > 0) x += o.movimiento(a).x;
        if (o.tipo == 0 && o.parte == 2) x = 0.5 + 0.28 * (suave(tramo(a, 24, 36)) - suave(tramo(a, 74, 88)));
        float objetivo = (float) Math.toDegrees(Math.atan2(x - 0.5, 0.85)) * 0.6F;
        o.foco = Mth.lerp(o.mezcla(4), o.foco, objetivo);
        boolean golpe = o.parte == 0 && a >= 16 && a < 36 && (a - 16) % 8 < 3 || a >= (o.parte == 2 ? 82 : 66) && a < (o.parte == 2 ? 85 : 69);
        o.cabeceo = Mth.lerp(o.mezcla(20), o.cabeceo, golpe ? 1.6F : 0);
        e.setYaw(e.getYaw() - o.foco);
        e.setPitch(e.getPitch() + o.cabeceo + Mth.sin(a * 0.09F) * 0.5F);
        e.setRoll(o.foco * 0.12F);
    }

    static void zoom(ViewportEvent.ComputeFov e) {
        if (activa == null || activa.parte < 0) return;
        float a = activa.ahora((float) e.getPartialTick());
        e.setFOV(70 - 8 * suave(tramo(a, 0, 20)));
    }

    // ---------- brazos ----------

    /** El brazo del jugador (con su skin), de fuera de la pantalla hasta la mano. */
    private void brazo(PoseStack pose, MultiBufferSource buffer, int luz, boolean derecho, Vec3 mano) {
        var mc = Minecraft.getInstance();
        var modelo = ((PlayerRenderer) (EntityRenderer<?>) mc.getEntityRenderDispatcher().getRenderer(mc.player)).getModel();
        Vec3 hombro = new Vec3(derecho ? 0.04 : 0.96, 0.98, -0.62);
        Vec3 d = mano.subtract(hombro).normalize();
        float grosor = 0.74F, largo = 1.5F;
        Vec3 origen = mano.subtract(d.scale(10 / 16.0 * largo));
        var lienzo = buffer.getBuffer(RenderType.entityTranslucent(mc.player.getSkin().texture()));
        for (ModelPart parte : derecho ? new ModelPart[]{modelo.rightArm, modelo.rightSleeve} : new ModelPart[]{modelo.leftArm, modelo.leftSleeve}) {
            PartPose antes = parte.storePose();
            boolean visible = parte.visible;
            parte.loadPose(PartPose.ZERO);
            parte.visible = true;
            pose.pushPose();
            pose.translate(origen.x, origen.y, origen.z);
            pose.mulPose(new Quaternionf().rotationTo(0, 1, 0, (float) d.x, (float) d.y, (float) d.z));
            pose.scale(grosor, largo, grosor);
            pose.translate(derecho ? 1 / 16.0 : -1 / 16.0, 0, 0);
            parte.render(pose, lienzo, luz, OverlayTexture.NO_OVERLAY);
            pose.popPose();
            parte.loadPose(antes);
            parte.visible = visible;
        }
    }

    // ---------- dibujo en el mundo ----------

    private void pintar(PoseStack pose, MultiBufferSource buffer, int luz, String ruta) {
        var mc = Minecraft.getInstance();
        mc.getItemRenderer().render(new ItemStack(Objetos.MESA_AFILADO.get()), ItemDisplayContext.NONE, false, pose, buffer, luz,
                OverlayTexture.NO_OVERLAY, mc.getModelManager().getModel(modelo(ruta)));
    }

    /** Herramienta de la mesa: su punto (ax,ay,az) se coloca en "donde"; en su sitio, ambos coinciden. */
    private void util(PoseStack pose, MultiBufferSource buffer, int luz, String nombre, Vec3 ancla, Vec3 donde, float giroZ) {
        pose.pushPose();
        pose.translate(donde.x, donde.y, donde.z);
        pose.mulPose(Axis.ZP.rotationDegrees(giroZ));
        pose.translate(0.5 - ancla.x / 16, 0.5 - ancla.y / 16, 0.5 - ancla.z / 16);
        pintar(pose, buffer, luz, "item/tools/" + nombre);
        pose.popPose();
    }

    private static Vec3 sitio(Vec3 ancla) {
        return ancla.scale(1 / 16.0);
    }

    /** Una pieza de la espada tumbada sobre la mesa, con la punta a la izquierda del personaje. */
    private void pieza(PoseStack pose, MultiBufferSource buffer, int luz, int p, boolean esNueva, Vec3 mover, float giro, float eje) {
        Vec3 c = centroDe(p).add(mover);
        pose.pushPose();
        pose.translate(c.x, c.y, c.z);
        pose.mulPose(Axis.ZP.rotationDegrees(giro));
        pose.mulPose(Axis.XP.rotationDegrees(65 + eje));
        pose.mulPose(Axis.ZP.rotationDegrees(-90));
        if (esNueva || vieja == null) {
            pose.scale(ESCALA, ESCALA, ESCALA);
            pose.translate(0, 0.5 - CENTRO[p] / 16, 0);
            pintar(pose, buffer, luz, "item/parts/" + (tipo > 0 || esNueva ? "sharpened_" : "") + material + (tipo == 0 ? "_sword_" : tipo == 1 ? "_axe_" : "_pickaxe_") + partes[p]);
        } else {
            icono(pose, buffer.getBuffer(RenderType.debugQuads()), p);
        }
        pose.popPose();
    }

    // La espada de Minecraft tal como estaba: su icono, con grosor y cortado en tres.
    private void icono(PoseStack pose, VertexConsumer v, int p) {
        float px = ESCALA / 16 * 1.3F;
        pose.translate(0, -(CENTRO[p] - MEDIO) / 16 * ESCALA, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(45));
        var m = pose.last().pose();
        for (int i = 0; i < vieja.getWidth(); i++) {
            for (int j = 0; j < vieja.getHeight(); j++) {
                int abgr = vieja.getPixelRGBA(i, j);
                if ((abgr >>> 24) == 0) continue;
                int a = i + 15 - j, b = Math.abs(i - (15 - j));
                int suya = tipo > 0 ? b >= 3 || a >= 20 ? 2 : a >= 17 ? 1 : 0 : a >= 8 && a <= 13 || b >= 3 && a < 17 ? 1 : a < 8 ? 0 : 2;
                if (suya != p) continue;
                int r = abgr & 0xFF, g = abgr >> 8 & 0xFF, az = abgr >> 16 & 0xFF;
                float x0 = (i - 8) * px, y0 = (7 - j) * px, x1 = x0 + px, y1 = y0 + px, z = px / 2;
                float[][][] caras = {
                        {{x0, y0, z}, {x1, y0, z}, {x1, y1, z}, {x0, y1, z}}, {{x0, y0, -z}, {x0, y1, -z}, {x1, y1, -z}, {x1, y0, -z}},
                        {{x0, y1, -z}, {x0, y1, z}, {x1, y1, z}, {x1, y1, -z}}, {{x0, y0, -z}, {x1, y0, -z}, {x1, y0, z}, {x0, y0, z}},
                        {{x0, y0, -z}, {x0, y0, z}, {x0, y1, z}, {x0, y1, -z}}, {{x1, y0, -z}, {x1, y1, -z}, {x1, y1, z}, {x1, y0, z}}};
                float[] sombra = {1, 1, 0.9F, 0.55F, 0.7F, 0.7F};
                for (int c = 0; c < 6; c++) {
                    for (float[] q : caras[c]) {
                        v.addVertex(m, q[0], q[1], q[2]).setColor((int) (r * sombra[c]), (int) (g * sombra[c]), (int) (az * sombra[c]), 255);
                    }
                }
            }
        }
    }

    static void dibujar(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || activa == null) return;
        activa.dibujarMesa(e);
    }

    private void dibujarMesa(RenderLevelStageEvent e) {
        var mc = Minecraft.getInstance();
        var estado = mc.level.getBlockState(mesa);
        if (!estado.is(Objetos.BLOQUE_MESA.get()) || !estado.getValue(MesaAfilado.EN_USO)) return;
        var pose = e.getPoseStack();
        Vec3 ojo = e.getCamera().getPosition();
        var buffer = mc.renderBuffers().bufferSource();
        int luz = LevelRenderer.getLightColor(mc.level, mesa.above());
        float a = parte < 0 ? 0 : ahora(e.getPartialTick().getGameTimeDeltaPartialTick(false));
        long nanos = System.nanoTime();
        dt = ultimoCuadro == 0 ? 0 : Math.min(0.1F, (nanos - ultimoCuadro) / 1e9F);
        ultimoCuadro = nanos;
        Vec3 previaDerecha = manoDerecha, previaIzquierda = manoIzquierda;
        calcularManos(a);
        // Sin saltos al cambiar de postura: las manos se deslizan hacia donde toca.
        manoDerecha = previaDerecha.lerp(manoDerecha, mezcla(22));
        manoIzquierda = previaIzquierda.lerp(manoIzquierda, mezcla(22));

        pose.pushPose();
        pose.translate(mesa.getX() - ojo.x, mesa.getY() - ojo.y, mesa.getZ() - ojo.z);
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - estado.getValue(MesaAfilado.FACING).toYRot()));
        pose.translate(-0.5, 0, -0.5);

        // muela: gira mientras se afila la hoja
        Vec3 eje = new Vec3(12, 17, 8);
        boolean gira = tipo == 0 ? parte == 2 && a >= 26 && a < 60 : tipo == 2 && parte == 1 && a >= 6 && a < 42;
        util(pose, buffer, luz, "grindstone", eje, sitio(eje), gira ? a * 38 : 0);

        // cubo: de la balda a la mesa para templar
        Vec3 balde = new Vec3(5, 7.5, 10);
        float sube = parte == 2 && tipo == 2 ? suave(tramo(a, 32, 45)) - suave(tramo(a, 78, 90)) : parte == 2 && tipo == 0 ? suave(tramo(a, 50, 64)) - suave(tramo(a, 78, 90)) : 0;
        Vec3 baldeEn = sitio(balde).lerp(new Vec3(0.84, 1.02, 0.2), sube);
        baldeVisto = baldeVisto == null ? baldeEn : baldeVisto.lerp(baldeEn, mezcla(18));
        util(pose, buffer, luz, "bucket", balde, baldeVisto, 0);

        // martillo y lima: en la mano del personaje cuando los usa
        Vec3 mazo = new Vec3(14, 12.4, 1.6), lima = new Vec3(14.8, 12.4, 13.8);
        boolean conMazo = !exito && parte >= 0 && a < 22 || parte == 0 && (a >= 8 && a < 36 || a >= 56 && a < 74) || parte == 1 && a >= 56 && a < 74;
        boolean conLima = parte == 1 && tipo != 2 && exito && a >= 8 && a < 40;
        float alto = exito ? alzada(a) : 1 - tramo(a, 10, 16);
        Vec3 mazoEn = conMazo ? centroDe(parte).add(0, 0.07 + alto * 0.35, 0) : sitio(mazo);
        Vec3 limaEn = conLima ? manoDerecha.add(0.08, -0.04, 0.03) : sitio(lima);
        mazoVisto = mazoVisto == null ? sitio(mazo) : mazoVisto.lerp(mazoEn, mezcla(22));
        limaVista = limaVista == null ? sitio(lima) : limaVista.lerp(limaEn, mezcla(22));
        util(pose, buffer, luz, "hammer", mazo, mazoVisto, conMazo ? -50 * alto : 0);
        util(pose, buffer, luz, "file", lima, limaVista, conLima ? -20 : 0);

        // la espada
        for (int p = 0; p < 3; p++) {
            if (parte >= 0 && !exito) {
                float s = Math.max(0, a - 16);
                double bote = 0.13 * Math.abs(Math.sin(s * 0.36)) * Math.exp(-s / 9), tiembla = 0.018 * Math.sin(s * 2.1) * Math.exp(-s / 7);
                pieza(pose, buffer, luz, p, nueva[p], new Vec3(tiembla, bote, 0), 0, 0);
                continue;
            }
            float torno = parte < 0 ? 0 : vuelta(a);
            int brillo = tipo == 2 && parte == 2 && p == 2 && a >= 18 && a < 66 ? 0xF000F0 : luz;
            Vec3 base = tipo > 0 ? movimiento(a) : parte == 2 ? manoDerecha.subtract(centroDe(0)) : Vec3.ZERO;
            if (p != parte) {
                pieza(pose, buffer, luz, p, nueva[p], base, 0, torno);
                continue;
            }
            float fuera = p == 2 ? tramo(a, 8, 20) : tramo(a, 36, 54);
            if (fuera < 1) {
                double dx = p == 0 ? -0.5 * fuera : p == 2 ? 0.8 * fuera : 0;
                double dy = (p == 1 ? 1.1 * fuera : 0) - 2 * fuera * fuera;
                pieza(pose, buffer, luz, p, nueva[p], base.add(dx, dy, p == 1 ? 0.3 * fuera : 0), fuera * (p == 1 ? 300 : p == 0 ? 160 : -50), torno);
            }
            float entra = p == 2 ? suave(tramo(a, 18, 30)) : suave(tramo(a, 48, 64));
            if (entra > 0) {
                float falta = 1 - entra;
                Vec3 desde = new Vec3(p == 0 ? -0.45 * falta : p == 2 ? 0.7 * falta : 0, p == 1 ? 0.4 * falta : 0, 0);
                pieza(pose, buffer, brillo, p, exito || nueva[p], base.add(desde), 0, torno);
            }
        }
        brazo(pose, buffer, luz, true, manoDerecha);
        brazo(pose, buffer, luz, false, manoIzquierda);
        dibujarChispas(pose, buffer.getBuffer(RenderType.debugQuads()));
        pose.popPose();
        buffer.endBatch();
    }
}
