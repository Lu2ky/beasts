package dev.beasts.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.beasts.Beasts;
import dev.beasts.entity.Bell;
import dev.beasts.entity.Guion;
import dev.beasts.entity.Personaje;
import dev.beasts.entity.Reina;
import dev.beasts.mundo.Camara;
import dev.beasts.mundo.Cuento;
import dev.beasts.red.Red;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * La historia contada a los ojos del jugador: Bell se le acerca, o la Reina le habla desde sus raíces, y dibujan en el aire
 * con polvo de luz lo que cuentan. No hay cámara aparte: es su propia vista, guiada con suavidad. Se salta agachándose.
 */
public final class EscenaBell {
    private static final int BELL_ID = -7341, MOTAS = 1100;
    private static final ResourceLocation MOTA = Beasts.id("textures/entity/mote.png");

    private static Map<String, float[]> figuras;
    private static Map<String, String> labios;

    private static int escena = -1, tick, linea, desvanece;
    private static BlockPos casa;
    /** Desde dónde mira el jugador, hacia dónde es «delante» y hacia dónde la derecha. */
    private static Vec3 origen, frente, lado;
    private static Bell bell;
    private static Personaje reina;
    private static Vec3 frena, destino;
    /** Por dónde va el teletransporte: 1 a 4 se afila y desaparece, 5 en adelante se abre en el sitio nuevo. */
    private static int salto, impulso;
    private static boolean suelto;
    private static float yaw, yawAntes, pitch, pitchAntes, mano, manoAntes;
    private static CameraType vista;
    private static SoundInstance voz;

    /** Las motas: dónde están, dónde estaban, a qué velocidad van y de qué color son. */
    private static final float[] P = new float[MOTAS * 3], A = new float[MOTAS * 3], V = new float[MOTAS * 3], RGB = new float[MOTAS * 3];
    private static float brillo, brilloAntes;
    private static String dibujo;
    private static int desdeDibujo;

    private EscenaBell() {
    }

    public static boolean activa() {
        return escena >= 0;
    }

    /** Para las pruebas: en qué frase va, o -1. */
    public static int estado() {
        return activa() ? linea : -1;
    }

    private static Guion.Linea[] guion() {
        return escena == Cuento.REINA ? Guion.REINA : Guion.ENCUENTRO;
    }

    // ---------- empezar y acabar ----------

    public static void empieza(Red.Cuenta c) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (activa()) acabar(mc, false);
        cargar(mc);
        escena = c.escena();
        casa = c.casa();
        tick = 0;
        linea = -1;
        suelto = false;
        frena = Vec3.ZERO;
        mano = manoAntes = brillo = brilloAntes = 0;
        dibujo = null;
        yaw = yawAntes = mc.player.getYRot();
        pitch = pitchAntes = mc.player.getXRot();
        vista = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setScreen(null);
        reina = null;
        if (escena == Cuento.REINA) {
            Vec3 f = Camara.fondo();
            frente = f;
            origen = casa.getBottomCenter().add(f.scale(Camara.ASIENTO - 5.1));
            for (Reina r : mc.level.getEntitiesOfClass(Reina.class, mc.player.getBoundingBox().inflate(16))) reina = r;
        } else {
            origen = mc.player.position();
            frente = despejado(mc);
        }
        lado = new Vec3(-frente.z, 0, frente.x);
        bell = Beasts.BELL.get().create(mc.level);
        bell.setId(BELL_ID);
        Vec3 p = sitio(mc, new double[]{3, 0, 0.6});
        bell.moveTo(p.x, p.y, p.z, 0, 0);
        bell.ver = bell.verAntes = 0;
        bell.gesto = "asoma";
        salto = 0;
        destino = null;
        mc.level.addEntity(bell);
    }

    private static void acabar(Minecraft mc, boolean avisa) {
        if (avisa) PacketDistributor.sendToServer(new Red.CuentaFin(escena));
        if (voz != null) mc.getSoundManager().stop(voz);
        voz = null;
        if (bell != null && mc.level != null) mc.level.removeEntity(BELL_ID, Entity.RemovalReason.DISCARDED);
        bell = null;
        if (reina != null) {
            reina.gesto = "idle";
            reina.labio = reina.labioAntes = 0;
        }
        reina = null;
        escena = -1;
        if (vista != null) mc.options.setCameraType(vista);
        vista = null;
    }

    private static void cargar(Minecraft mc) {
        if (figuras != null) return;
        figuras = new HashMap<>();
        labios = new HashMap<>();
        for (var e : leer(mc, "bell/figuras.json").entrySet()) {
            var l = e.getValue().getAsJsonArray();
            float[] f = new float[MOTAS * 6];
            for (int i = 0; i < MOTAS; i++) {
                var m = l.get(i % l.size()).getAsJsonArray();
                for (int k = 0; k < 3; k++) f[i * 6 + k] = m.get(k).getAsFloat();
                int c = m.get(3).getAsInt();
                f[i * 6 + 3] = (c >> 16 & 255) / 255F;
                f[i * 6 + 4] = (c >> 8 & 255) / 255F;
                f[i * 6 + 5] = (c & 255) / 255F;
            }
            figuras.put(e.getKey(), f);
        }
        for (var e : leer(mc, "bell/labios.json").entrySet()) labios.put(e.getKey(), e.getValue().getAsString());
    }

    private static JsonObject leer(Minecraft mc, String que) {
        try (var r = new InputStreamReader(mc.getResourceManager().getResourceOrThrow(Beasts.id(que)).open(), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        } catch (java.io.IOException x) {
            throw new java.io.UncheckedIOException(x);
        }
    }

    // ---------- el sitio ----------

    /** Hacia dónde hay más sitio para verla venir, cerca de donde ya miraba. */
    private static Vec3 despejado(Minecraft mc) {
        double mejor = -1e9;
        Vec3 f = Vec3.directionFromRotation(0, yaw);
        for (int i = -8; i < 8; i++) {
            Vec3 d = Vec3.directionFromRotation(0, yaw + i * 22.5F), s = new Vec3(-d.z, 0, d.x);
            double nota = -Math.abs(i) * 0.45;
            for (int k = -2; k <= 2; k++) {
                Vec3 v = d.scale(5).add(s.scale(k * 1.4));
                nota += Math.min(5, libre(mc, v)) * (Math.abs(k) < 2 ? 1.4 : 0.8);
                Double y = suelo(mc, origen.add(v.scale(0.75)));
                nota -= y == null ? 5 : Math.abs(y - origen.y) * 0.9;
            }
            if (nota > mejor) {
                mejor = nota;
                f = d;
            }
        }
        return f;
    }

    private static double libre(Minecraft mc, Vec3 v) {
        Vec3 o = origen.add(0, 1.5, 0);
        var h = mc.level.clip(new ClipContext(o, o.add(v), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        return h.getType() == HitResult.Type.MISS ? v.length() : h.getLocation().distanceTo(o);
    }

    private static Double suelo(Minecraft mc, Vec3 p) {
        for (int y = 3; y >= -5; y--) {
            BlockPos b = BlockPos.containing(p.x, origen.y + y, p.z);
            var forma = mc.level.getBlockState(b).getCollisionShape(mc.level, b);
            if (!forma.isEmpty()) return y == 3 ? null : b.getY() + forma.max(net.minecraft.core.Direction.Axis.Y);
            if (!mc.level.getFluidState(b).isEmpty()) return b.getY() + 1.0;
        }
        return null;
    }

    /** Delante, a la derecha y sobre el suelo: un punto del mundo. */
    private static Vec3 sitio(Minecraft mc, double[] p) {
        Vec3 q = origen.add(frente.scale(p[0])).add(lado.scale(p[1]));
        Double y = escena == Cuento.REINA ? Double.valueOf(origen.y) : suelo(mc, q);
        return new Vec3(q.x, Mth.clamp(y == null ? origen.y : y, origen.y - 2.5, origen.y + 1.6) + p[2], q.z);
    }

    private static double[] donde(String clave) {
        if (escena == Cuento.REINA) return switch (clave) {
            case "viva" -> new double[]{2.5, 0.75, 0.85};
            case "llegaste" -> new double[]{2.7, 1.15, 0.7};
            case "raro" -> new double[]{2.3, 1.15, 0.8};
            case "ire" -> new double[]{1.8, 0.75, 0.75};
            default -> new double[]{2.9, 1.25, 0.75};
        };
        return switch (clave) {
            case "lejos" -> new double[]{3.7, 0.9, 0.75};
            case "colmillos" -> new double[]{2.2, 0.5, 0.7};
            case "nombre" -> new double[]{1.8, -0.15, 0.62};
            case "cartas" -> new double[]{2.3, -0.95, 0.8};
            case "tarde" -> new double[]{2.2, -0.9, 0.4};
            case "pastor", "barquera" -> new double[]{2.5, -1.05, 0.85};
            case "huellas" -> new double[]{2.7, 1.9, 0.6};
            case "ogros" -> new double[]{2.5, 1.95, 0.75};
            case "todos" -> new double[]{2.2, 1.6, 0.65};
            case "cancion" -> new double[]{2.2, -0.9, 0.5};
            case "arboles" -> new double[]{2.4, -0.7, 0.6};
            case "espera" -> new double[]{1.35, 0.05, 0.62};
            case "cerca" -> new double[]{1.9, 0.1, 0.8};
            default -> new double[]{2.4, -1.0, 0.75};
        };
    }

    /** En qué frases no va volando, sino que desaparece y sale en otro lado. */
    private static boolean brinca(String clave) {
        return escena == Cuento.REINA ? clave.equals("raro") : clave.equals("casa") || clave.equals("huellas") || clave.equals("cancion");
    }

    /** El centro del dibujo. */
    private static Vec3 lienzo() {
        double[] p = escena == Cuento.REINA ? new double[]{3.2, -1.75, 1.75} : new double[]{3.1, 0.55, 1.65};
        return origen.add(frente.scale(p[0])).add(lado.scale(p[1])).add(0, p[2], 0);
    }

    private static float hacia(Vec3 de, Vec3 a) {
        return (float) Math.toDegrees(Math.atan2(a.z - de.z, a.x - de.x)) - 90;
    }

    // ---------- cada tick ----------

    static void registrar() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((ClientTickEvent.Post e) -> tick(Minecraft.getInstance()));
        bus.addListener((RenderFrameEvent.Pre e) -> {
            var j = Minecraft.getInstance().player;
            if (!activa() || j == null) return;
            // la vista es la suya: solo se la llevan con suavidad
            float u = e.getPartialTick().getGameTimeDeltaPartialTick(false);
            j.setYRot(Mth.rotLerp(u, yawAntes, yaw));
            j.setXRot(Mth.lerp(u, pitchAntes, pitch));
            j.yRotO = j.getYRot();
            j.xRotO = j.getXRot();
        });
        // la vista se cierra un poco sobre quien habla
        bus.addListener((net.neoforged.neoforge.client.event.ViewportEvent.ComputeFov e) -> {
            if (!activa() || !e.usedConfiguredFov()) return;
            float t = tick + (float) e.getPartialTick(), u = Mth.clamp(Math.min((t - 30) / 40, (Cuento.dura(escena) - t) / 20), 0, 1);
            e.setFOV(Mth.lerp(u * u * (3 - 2 * u), e.getFOV(), 54));
        });
        bus.addListener((MovementInputUpdateEvent e) -> {
            if (!activa()) return;
            var i = e.getInput();
            i.leftImpulse = i.forwardImpulse = 0;
            i.up = i.down = i.left = i.right = i.jumping = i.shiftKeyDown = false;
        });
        bus.addListener((InputEvent.InteractionKeyMappingTriggered e) -> {
            if (!activa()) return;
            e.setSwingHand(false);
            e.setCanceled(true);
        });
        bus.addListener((RenderHandEvent e) -> mano(e));
        bus.addListener((RenderLevelStageEvent e) -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) motas(e);
        });
        bus.addListener((RenderGuiEvent.Pre e) -> letras(e));
    }

    private static void tick(Minecraft mc) {
        if (!activa() || mc.isPaused()) return;
        if (mc.level == null || mc.player == null || !mc.player.isAlive() || bell == null || bell.level() != mc.level) {
            acabar(mc, mc.getConnection() != null && mc.level != null);
            return;
        }
        suelto |= !mc.options.keyShift.isDown();
        if (++tick >= Cuento.dura(escena) || tick > 12 && suelto && mc.options.keyShift.isDown()) {
            acabar(mc, true);
            return;
        }
        var j = mc.player;
        // ante la Reina, sus propios pasos lo ponen delante
        Vec3 falta = origen.subtract(j.position()).multiply(1, 0, 1);
        if (escena == Cuento.REINA && falta.length() > 0.15 && tick < 90) j.setDeltaMovement(falta.normalize().scale(Math.min(0.11, falta.length() * 0.3)).add(0, j.getDeltaMovement().y, 0));
        int t = tick - Cuento.ANTES;
        var g = guion();
        if (tick == 6) efecto(mc, escena == Cuento.REINA ? "forest.alive" : "forest.creak", 0.9F);
        if (escena == Cuento.ENCUENTRO) {
            // sale de la nada a un lado y a otro, y por fin delante, casi encima
            if (tick == 14) brincar(sitio(mc, new double[]{5, -3.6, 1}));
            if (tick == 25) brincar(null);
            if (tick == 31) brincar(sitio(mc, new double[]{4, 3, 1.3}));
            if (tick == 42) brincar(null);
            if (tick == 51) brincar(sitio(mc, new double[]{1.6, 0.25, 0.75}));
        } else if (tick == Cuento.ANTES + Guion.REINA[1].ini() - 8) brincar(sitio(mc, new double[]{2.1, 0.9, 0.9}));
        while (linea + 1 < g.length && t >= g[linea + 1].ini()) habla(mc, g[++linea]);
        Guion.Linea l = linea < 0 ? null : g[linea];
        moverBell(mc, l, t);
        labios(l, t);
        mirar(mc, l, t);
        polvo(l, t);
        manoAntes = mano;
        boolean tiende = l != null && l.clave().equals("espera") && t - l.ini() > 24;
        mano += ((tiende ? 1 : 0) - mano) * 0.13F;
    }

    private static void habla(Minecraft mc, Guion.Linea l) {
        if (voz != null) mc.getSoundManager().stop(voz);
        mc.getSoundManager().play(voz = new Voz("voice.bell." + (escena == Cuento.REINA ? "queen." : "meeting.") + l.voz() + ".en"));
        if (l.reina() && reina != null) reina.gesto = l.gesto();
        else if (!l.reina()) bell.gesto = l.gesto();
        // la que escucha también actúa
        if (l.reina()) bell.gesto = switch (l.clave()) {
            case "llegaste", "salir" -> "llora";
            case "nosotros", "vulkorath" -> "sorpresa";
            case "piel" -> "anora";
            case "gracias" -> "saluda";
            default -> "idle";
        };
        else if (reina != null) reina.gesto = "mira";
        if (!l.reina() && brinca(l.clave())) brincar(sitio(mc, donde(l.clave())));
        // cada frase arranca con un impulso: hacia arriba si se exalta, hacia abajo si le pesa
        boolean pena = bell.gesto.equals("llora") || bell.gesto.equals("anora");
        frena = frena.add((mc.level.random.nextDouble() - 0.5) * 0.05, pena ? -0.03 : 0.045, (mc.level.random.nextDouble() - 0.5) * 0.05);
        bell.tiembla = switch (bell.gesto) {
            case "llora" -> 0.9F;
            case "asoma" -> 0.7F;
            case "rabia" -> 0.6F;
            case "anora", "suplica" -> 0.3F;
            default -> 0;
        };
    }

    /** Desaparece donde está y sale en ese punto; null, desaparece sin más. */
    private static void brincar(Vec3 a) {
        destino = a;
        // si no se la veía, va directa a salir
        salto = bell.ver < 0.05F ? 4 : 1;
        if (salto == 1) {
            estallar(bell.position(), false);
            suena("bell.vanish", bell.position());
        }
    }

    private static void estallar(Vec3 p, boolean sale) {
        var n = bell.level();
        var r = n.random;
        for (int i = 0; i < 18; i++) {
            double g = r.nextDouble() * Math.PI * 2, y = r.nextDouble() * 1.1, d = sale ? 0.1 : 0.35, v = sale ? 0.07 + r.nextDouble() * 0.07 : -0.05;
            n.addParticle(i % 4 == 0 ? Beasts.PETALO.get() : Beasts.DESTELLO.get(), p.x + Math.cos(g) * d, p.y + y, p.z + Math.sin(g) * d, Math.cos(g) * v, (r.nextDouble() - 0.4) * 0.08, Math.sin(g) * v);
        }
    }

    private static void suena(String cual, Vec3 p) {
        bell.level().playLocalSound(p.x, p.y + 0.8, p.z, SoundEvent.createVariableRangeEvent(Beasts.id(cual)), SoundSource.NEUTRAL, 0.55F, 0.95F + bell.level().random.nextFloat() * 0.12F, false);
    }

    private static void moverBell(Minecraft mc, Guion.Linea l, int t) {
        Vec3 ojos = mc.player.getEyePosition();
        bell.verAntes = bell.ver;
        bell.caeAntes = bell.cae;
        bell.ladeaAntes = bell.ladea;
        // el teletransporte: cuatro ticks para afilarse, siete para abrirse, y al abrirse se pasa un poco
        if (salto > 0) {
            if (salto <= 4) {
                bell.ver = Math.max(0, bell.ver - 0.3F);
                if (salto == 4) {
                    bell.ver = 0;
                    if (destino == null) salto = -1;
                    else {
                        bell.moveTo(destino.x, destino.y, destino.z, hacia(destino, ojos) + (mc.level.random.nextBoolean() ? 40 : -40), 0);
                        bell.setOldPosAndRot();
                        bell.verAntes = 0;
                        frena = ojos.subtract(destino).multiply(1, 0, 1).normalize().scale(0.05).add(0, 0.06, 0);
                        estallar(destino, true);
                        suena("bell.appear", destino);
                    }
                }
            } else bell.ver = switch (salto) {
                case 5 -> 0.3F;
                case 6 -> 0.8F;
                case 7 -> 1.16F;
                case 8 -> 1.08F;
                case 9 -> 0.97F;
                default -> 1;
            };
            if (++salto > 10) salto = 0;
        }
        if (l != null && linea == guion().length - 1 && t == l.ini() + l.habla() + 10) brincar(null);

        Vec3 p = bell.position(), meta = l == null ? p : sitio(mc, l.clave().equals("puerta") ? new double[]{2.1, 0.9, 0.9} : donde(l.clave()));
        // nunca está quieta en el aire: se mece sin repetirse
        double h = tick * 0.05;
        meta = meta.add(0.13 * Math.sin(h * 1.3) + 0.07 * Math.sin(h * 2.9 + 1), 0.09 * Math.sin(h * 1.9 + 2) + 0.05 * Math.sin(h * 3.7), 0.13 * Math.sin(h * 1.1 + 4) + 0.07 * Math.sin(h * 2.3 + 2));
        Vec3 falta = meta.subtract(p), lejos = falta.length() > 2.2 ? falta.normalize().scale(2.2) : falta;
        // tira hacia su sitio con un muelle flojo, y de lado: por eso llega en curva y se pasa
        Vec3 curva = new Vec3(-lejos.z, 0, lejos.x).scale((linea & 1) == 0 ? 0.013 : -0.013), antes = frena;
        frena = frena.scale(0.86).add(lejos.scale(0.021)).add(curva);
        if (--impulso < 0) {
            impulso = 26 + mc.level.random.nextInt(40);
            frena = frena.add((mc.level.random.nextDouble() - 0.5) * 0.06, mc.level.random.nextDouble() * 0.035, (mc.level.random.nextDouble() - 0.5) * 0.06);
        }
        bell.setPos(p.add(frena));

        Vec3 mira = ojos;
        if (l != null && escena == Cuento.REINA && reina != null && (l.reina() || l.clave().equals("viva") || l.clave().equals("culpa") || l.clave().equals("oido"))) mira = reina.getEyePosition();
        else if (l != null && l.figura() != null && ((t - l.ini()) / 34 & 1) == 0) mira = lienzo();
        else if (l != null && l.clave().equals("espera") == false && l.gesto().equals("llora") && t - l.ini() < 40) mira = bell.getEyePosition().add(frente.scale(-1)).add(0, -0.9, 0);
        bell.mira = mira;
        // los ojos van primero, la cabeza detrás y el cuerpo el último, y solo si hace falta
        float gira = Mth.wrapDegrees(hacia(bell.position(), mira.lerp(ojos, 0.45)) - bell.getYRot());
        bell.setYRot(bell.getYRot() + Mth.clamp(gira * 0.11F, -11, 11));

        // se tiende hacia donde vuela y se ladea en las curvas
        Vec3 f = Vec3.directionFromRotation(0, bell.getYRot()), acel = frena.subtract(antes), v = frena.scale(0.75).add(acel.scale(5));
        bell.cae += (Mth.clamp((float) v.dot(f) * 190, -30, 42) - bell.cae) * 0.2F;
        bell.ladea += (Mth.clamp((float) (v.x * f.z - v.z * f.x) * -170, -28, 28) - bell.ladea) * 0.2F;
        bell.brio = Mth.clamp((float) (frena.length() * 6 + Math.max(0, acel.y) * 18), 0, 1);
        var r = mc.level.random;
        if (bell.ver > 0.5F && r.nextFloat() < 0.07F + bell.brio * 0.6F) mc.level.addParticle(Beasts.DESTELLO.get(), p.x - f.x * 0.35 + (r.nextDouble() - 0.5) * 0.5, p.y + 0.05 + r.nextDouble() * 0.45, p.z - f.z * 0.35 + (r.nextDouble() - 0.5) * 0.5, 0, -0.015, 0);
    }

    private static void labios(Guion.Linea l, int t) {
        bell.labioAntes = bell.labio;
        if (reina != null) reina.labioAntes = reina.labio;
        float abre = 0;
        if (l != null) {
            String s = labios.get((escena == Cuento.REINA ? "reina." : "encuentro.") + l.clave() + ".en");
            int i = t - l.ini();
            if (s != null && i >= 0 && i < s.length()) abre = (s.charAt(i) - '0') / 9F;
        }
        bell.labio += ((l != null && !l.reina() ? abre : 0) - bell.labio) * 0.65F;
        if (reina != null) reina.labio += ((l != null && l.reina() ? abre : 0) - reina.labio) * 0.65F;
    }

    private static void mirar(Minecraft mc, Guion.Linea l, int t) {
        Vec3 ojo = mc.player.getEyePosition(), cara = bell.position().add(0, 0.78, 0), real = reina == null ? cara : reina.position().add(0, 1.95, 0), m = cara;
        double tira = 0.1;
        if (escena == Cuento.REINA) {
            if (l == null || l.reina()) m = real;
            // al entrar, la recorre de las raíces a la corona
            if (l == null) m = reina == null ? real : reina.position().add(0, 0.4 + 2.2 * Mth.clamp(tick / 60.0, 0, 1), 0);
        } else if (l == null) {
            // un destello a un lado, otro al otro: la busca, y de pronto la tiene delante
            double g = tick < 17 ? 0 : tick < 33 ? -0.6 : tick < 53 ? 0.62 : 0;
            if (tick < 53) m = ojo.add(frente.scale(6)).add(lado.scale(6 * g)).add(0, -0.4, 0);
            tira = tick < 53 ? 0.12 : 0.2;
        }
        if (l != null && l.figura() != null) {
            int va = t - l.ini();
            // primero quien habla, luego el dibujo, sin perder a ninguno de los dos
            double u = va < 10 ? 0.12 : 0.52;
            m = m.lerp(lienzo(), u);
            tira = 0.06;
        }
        if (escena == Cuento.ENCUENTRO && l != null && l.clave().equals("rey") && t - l.ini() > 8 && t - l.ini() < 34) {
            // «sube al gran árbol»: la vista va hasta la copa
            Vec3 d = casa.getBottomCenter().subtract(ojo);
            m = ojo.add(d.normalize().scale(6));
            tira = 0.1;
        }
        Vec3 d = m.subtract(ojo);
        float y = (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90, x = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
        // respira, y no se queda clavada
        y += Mth.sin(tick * 0.043F) * 0.7F;
        x += Mth.sin(tick * 0.071F) * 0.5F;
        yawAntes = yaw;
        pitchAntes = pitch;
        yaw += Mth.clamp(Mth.wrapDegrees(y - yaw) * tira, -9, 9);
        pitch += Mth.clamp((x - pitch) * tira, -6, 6);
    }

    // ---------- el polvo ----------

    private static void polvo(Guion.Linea l, int t) {
        String quiere = l == null ? null : l.figura();
        RandomSource r = Minecraft.getInstance().level.random;
        if (quiere != null && !quiere.equals(dibujo)) {
            if (dibujo == null || brillo < 0.05F) {
                // brota de la mano de Bell, o del suelo donde beben las raíces
                Vec3 o = l.reina() ? origen.add(frente.scale(3.2)).add(0, 0.15, 0) : bell.position().add(0, 0.9, 0);
                for (int i = 0; i < MOTAS; i++) {
                    P[i * 3] = (float) (o.x - origen.x + (r.nextFloat() - 0.5F) * 0.3F);
                    P[i * 3 + 1] = (float) (o.y - origen.y + (r.nextFloat() - 0.5F) * 0.3F);
                    P[i * 3 + 2] = (float) (o.z - origen.z + (r.nextFloat() - 0.5F) * 0.3F);
                    V[i * 3] = V[i * 3 + 1] = V[i * 3 + 2] = 0;
                }
            }
            desdeDibujo = tick;
        }
        if (quiere != null) dibujo = quiere;
        System.arraycopy(P, 0, A, 0, P.length);
        brilloAntes = brillo;
        brillo = Mth.clamp(brillo + (quiere != null ? 0.07F : -0.035F), 0, 1);
        if (dibujo == null || brillo <= 0) {
            dibujo = quiere;
            return;
        }
        float[] f = figuras.get(dibujo);
        Vec3 c = lienzo().subtract(origen), n = c.multiply(1, 0, 1).normalize();
        Vec3 der = new Vec3(-n.z, 0, n.x);
        float talla = 1.75F, hace = tick - desdeDibujo;
        for (int i = 0; i < MOTAS; i++) {
            int k = i * 3, m = i * 6;
            float x = f[m] * talla, y = f[m + 1] * talla, z = f[m + 2] * talla;
            float ola = Mth.sin(tick * 0.09F + i * 0.7F) * 0.012F;
            double mx = c.x + der.x * x + n.x * z, my = c.y + y + ola, mz = c.z + der.z * x + n.z * z;
            // cada mota sale a su tiempo y da una vuelta antes de encontrar su sitio
            boolean ya = quiere != null && hace > i * 7919 % 19;
            float tira = ya ? 0.055F : 0, roza = ya ? 0.79F : 0.93F;
            V[k] = V[k] * roza + (float) (mx - P[k]) * tira;
            V[k + 1] = V[k + 1] * roza + (float) (my - P[k + 1]) * tira;
            V[k + 2] = V[k + 2] * roza + (float) (mz - P[k + 2]) * tira;
            if (!ya || hace < 26) {
                float g = i * 0.61F + tick * 0.16F;
                V[k] += Mth.cos(g) * 0.006F;
                V[k + 1] += quiere == null ? 0.0022F : Mth.sin(g * 1.3F) * 0.004F;
                V[k + 2] += Mth.sin(g) * 0.006F;
            }
            for (int q = 0; q < 3; q++) {
                P[k + q] += V[k + q];
                RGB[k + q] += (f[m + 3 + q] - RGB[k + q]) * 0.13F;
            }
        }
    }

    private static void motas(RenderLevelStageEvent e) {
        if (!activa() || dibujo == null || brillo <= 0) return;
        var mc = Minecraft.getInstance();
        float u = e.getPartialTick().getGameTimeDeltaPartialTick(false), luz = Mth.lerp(u, brilloAntes, brillo);
        Vec3 cam = e.getCamera().getPosition();
        Vector3f der = new Vector3f(e.getCamera().getLeftVector()).negate(), arr = new Vector3f(e.getCamera().getUpVector());
        float ox = (float) (origen.x - cam.x), oy = (float) (origen.y - cam.y), oz = (float) (origen.z - cam.z);
        var buffers = mc.renderBuffers().bufferSource();
        var tipo = RenderType.entityTranslucentEmissive(MOTA);
        VertexConsumer b = buffers.getBuffer(tipo);
        PoseStack.Pose pose = e.getPoseStack().last();
        for (int i = 0; i < MOTAS; i++) {
            int k = i * 3;
            float x = ox + Mth.lerp(u, A[k], P[k]), y = oy + Mth.lerp(u, A[k + 1], P[k + 1]), z = oz + Mth.lerp(u, A[k + 2], P[k + 2]);
            float s = 0.017F + 0.013F * (i * 31 % 10) / 10F, tit = 0.72F + 0.28F * Mth.sin((tick + u) * 0.23F + i * 2.4F);
            int c = (int) (luz * tit * 255) << 24 | (int) (Mth.clamp(RGB[k], 0, 1) * 255) << 16 | (int) (Mth.clamp(RGB[k + 1], 0, 1) * 255) << 8 | (int) (Mth.clamp(RGB[k + 2], 0, 1) * 255);
            for (int q = 0; q < 4; q++) {
                float a = (q == 0 || q == 3 ? -s : s), h = q < 2 ? -s : s;
                b.addVertex(pose, x + der.x * a + arr.x * h, y + der.y * a + arr.y * h, z + der.z * a + arr.z * h).setColor(c).setUv(q == 0 || q == 3 ? 0 : 1, q < 2 ? 1 : 0)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
            }
        }
        buffers.endBatch(tipo);
    }

    // ---------- la mano del jugador ----------

    private static void mano(RenderHandEvent e) {
        if (!activa()) return;
        e.setCanceled(true);
        var mc = Minecraft.getInstance();
        float u = Mth.lerp(e.getPartialTick(), manoAntes, mano);
        if (u < 0.02F || e.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND || !(mc.getEntityRenderDispatcher().getRenderer(mc.player) instanceof PlayerRenderer pr)) return;
        // el brazo se tiende hacia la mano que le ofrece Bell
        float s = u * u * (3 - 2 * u), v = Mth.sin((tick + e.getPartialTick()) * 0.11F) * 0.012F;
        PoseStack p = e.getPoseStack();
        p.pushPose();
        p.translate(0.56F - 0.16F * s, -1.35F + 0.92F * s + v, -0.72F - 0.22F * s);
        p.mulPose(Axis.YP.rotationDegrees(45));
        p.translate(-1, 3.6F, 3.5F);
        p.mulPose(Axis.ZP.rotationDegrees(120));
        p.mulPose(Axis.XP.rotationDegrees(200));
        p.mulPose(Axis.YP.rotationDegrees(-135));
        p.translate(5.6F, 0, 0);
        pr.renderRightHand(p, e.getMultiBufferSource(), e.getPackedLight(), mc.player);
        p.popPose();
    }

    // ---------- franjas y letras ----------

    private static void letras(RenderGuiEvent.Pre e) {
        if (!activa()) return;
        e.setCanceled(true);
        var mc = Minecraft.getInstance();
        var g = e.getGuiGraphics();
        float t = tick + e.getPartialTick().getGameTimeDeltaPartialTick(false);
        int w = g.guiWidth(), h = g.guiHeight();
        float abre = Mth.clamp(Math.min(t / 16, (Cuento.dura(escena) - t) / 14), 0, 1);
        abre = abre * abre * (3 - 2 * abre);
        int franja = (int) (h * 0.08F * abre), baja = (int) (h * 0.145F * abre);
        // los bordes se oscurecen: solo importa quien habla
        for (int i = 0; i < 14; i++) {
            int a = (int) (abre * (14 - i) * 3.2F) << 24, x = w * i / 110;
            g.fill(x, franja, w * (i + 1) / 110, h - baja, a);
            g.fill(w - w * (i + 1) / 110, franja, w - x, h - baja, a);
        }
        g.fill(0, 0, w, franja, 0xFF000000);
        g.fill(0, h - baja, w, h, 0xFF000000);
        Component salta = Component.translatable("cinematica.beasts.saltar", mc.options.keyShift.getTranslatedKeyMessage());
        if (t > 16) g.drawString(mc.font, salta, w - mc.font.width(salta) - 8, franja / 2 - 4, 0x90FFFFFF);
        if (linea < 0) return;
        Guion.Linea l = guion()[linea];
        float va = t - Cuento.ANTES - l.ini(), queda = l.habla() + 12 - va;
        int alfa = (int) (Mth.clamp(Math.min(va / 5, queda / 6), 0, 1) * 255);
        if (alfa < 8) return;
        // hasta que dicen quiénes son, no hay nombre
        boolean sabe = l.reina() ? linea > 1 : escena == Cuento.REINA || linea > 1;
        Component nombre = Component.translatable("bell.beasts." + (!sabe ? "nadie" : l.reina() ? "reina" : "bell"));
        var texto = mc.font.split(Component.translatable("bell.beasts." + (escena == Cuento.REINA ? "reina." : "encuentro.") + l.clave()), (int) (w * 0.72F));
        int y = h - baja + (baja - 12 - texto.size() * 11) / 2;
        g.drawCenteredString(mc.font, nombre, w / 2, y, alfa << 24 | (l.reina() ? 0xF4D27A : 0xA8E6A0));
        for (int i = 0; i < texto.size(); i++) g.drawCenteredString(mc.font, texto.get(i), w / 2, y + 12 + i * 11, alfa << 24 | 0xFFFFFF);
    }

    // ---------- sonido ----------

    private static void efecto(Minecraft mc, String cual, float fuerza) {
        mc.level.playLocalSound(mc.player.getX(), mc.player.getY() + 1, mc.player.getZ(), BuiltInRegistries.SOUND_EVENT.get(Beasts.id(cual)), SoundSource.AMBIENT, fuerza, 1, false);
    }

    /** Se oye igual de cerca mire a donde mire: la frase no se puede perder. */
    private static final class Voz extends AbstractSoundInstance {
        Voz(String cual) {
            super(SoundEvent.createVariableRangeEvent(Beasts.id(cual)), SoundSource.VOICE, SoundInstance.createUnseededRandom());
            attenuation = Attenuation.NONE;
            relative = true;
        }
    }
}
