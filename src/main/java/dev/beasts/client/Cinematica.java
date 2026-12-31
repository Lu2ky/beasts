package dev.beasts.client;

import dev.beasts.Beasts;
import dev.beasts.mundo.Bosque;
import dev.beasts.mundo.Plano;
import dev.beasts.mundo.Salon;
import dev.beasts.red.Red;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Tomas cortas durante la pelea con el Rey Ogro: enseñan cómo se deteriora el árbol. Solo mueven la cámara;
 * mientras duran, el servidor protege a quien mira y el jefe espera. Se saltan con la tecla de agacharse.
 */
public final class Cinematica {
    /** Desde y hasta (ticks), qué sigue, cámara al empezar y al acabar, a dónde mira al empezar y al acabar, campo de visión y temblor. */
    private record Toma(int ini, int fin, Sitio sitio, double[] c0, double[] c1, double[] m0, double[] m1, float fov, float tiembla) {
    }

    /** DENTRO y FUERA: x hacia la puerta, y sobre el suelo del salón, z de lado. JEFE: x hacia donde mira el jefe. VETA: x es la fracción del camino entre la veta y su mirador. */
    private enum Sitio { DENTRO, FUERA, JEFE, VETA }

    private static double[] v(double x, double y, double z) {
        return new double[]{x, y, z};
    }

    private static Toma[] tomas(int cual) {
        return switch (cual) {
            // la savia sube ardiendo por el tronco
            case Salon.CINE_FURIA -> new Toma[]{
                    new Toma(0, 40, Sitio.JEFE, v(9, 2.2, 3), v(7, 2.8, 1.5), v(0, 4.4, 0), v(0, 4.8, 0), 62, 0.05F),
                    new Toma(40, 112, Sitio.FUERA, v(58, -30, 30), v(66, 0, 26), v(0, -36, 0), v(0, 4, 0), 68, 0.02F)};
            // se apaga entero y todo corre hacia el rey
            case Salon.CINE_CAPULLO -> new Toma[]{
                    new Toma(0, 48, Sitio.FUERA, v(70, 4, -26), v(64, 2, -32), v(0, -6, 0), v(0, -2, 0), 66, 0),
                    new Toma(48, 98, Sitio.JEFE, v(13, 8, 7), v(9.5, 6.5, -2), v(0, 3, 0), v(0, 4.5, 0), 68, 0.01F)};
            // nace el hada, se abre el techo y el árbol florece
            case Salon.CINE_FLORECE -> new Toma[]{
                    new Toma(0, 46, Sitio.JEFE, v(9.5, 2.4, -5), v(7, 2, -2), v(0, 2.4, 0), v(0, 1.6, 0), 62, 0),
                    new Toma(46, 100, Sitio.JEFE, v(4.8, 3.4, 1.8), v(5.6, 2.3, -1.4), v(0, 0.8, 0), v(0, 2.1, 0), 62, 0),
                    new Toma(100, 142, Sitio.DENTRO, v(5, 1.2, 3), v(1.5, 3, 0.8), v(-1, 13, 0), v(0, 18, 0), 80, 0),
                    new Toma(142, 204, Sitio.FUERA, v(52, 44, 34), v(68, 24, 22), v(0, 18, 0), v(0, 2, 0), 68, 0),
                    new Toma(204, 300, Sitio.FUERA, v(50, -27, 34), v(66, -20, 14), v(8, -38, 0), v(18, -42, 0), 72, 0.05F),
                    // desde el aire: las raíces se abren por el monte
                    new Toma(300, 432, Sitio.FUERA, v(62, -14, 14), v(104, 14, 4), v(40, -44, 10), v(60, -46, 16), 80, 0.03F),
                    new Toma(432, 496, Sitio.VETA, v(0.8, 0, 0), v(0.3, -0.25, 0), v(0, 0, 0), v(0, 0, 0), 56, 0.02F)};
            // se marchita
            case Salon.CINE_MARCHITA -> new Toma[]{
                    new Toma(0, 36, Sitio.JEFE, v(6, 2.4, 2.5), v(4.6, 2.2, 1.2), v(0, 1.8, 0), v(0, 1.7, 0), 58, 0.03F),
                    new Toma(36, 108, Sitio.FUERA, v(74, 10, 24), v(66, 2, 34), v(0, 12, 0), v(0, -4, 0), 70, 0.03F),
                    new Toma(108, 156, Sitio.DENTRO, v(11.5, 3.6, 9), v(10.5, 2.4, 12), v(5.5, -1, 19.5), v(4, -1.2, 20), 72, 0.08F)};
            // amanece sobre lo que queda
            default -> new Toma[]{
                    new Toma(0, 60, Sitio.DENTRO, v(-6, 1.4, 3), v(-4, 2.2, 2), v(2, 9, 0), v(0, 18, 0), 78, 0),
                    new Toma(60, 190, Sitio.FUERA, v(60, -2, 38), v(78, 14, 20), v(0, 2, 0), v(0, 0, 0), 66, 0)};
        };
    }

    private static Toma[] guion;
    private static int cual, dura, tick, jefeId;
    private static BlockPos casa;
    private static double giroFuera, giroJefe;
    private static boolean suelto, visto;
    private static Vec3 ultimoJefe;
    private static Entity camara, propia;
    private static CameraType vista;
    private static float yaw, pitch, fov;

    private Cinematica() {
    }

    public static void empieza(Red.Cine c) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        cual = c.cual();
        dura = c.dura();
        casa = c.casa();
        jefeId = c.jefe();
        tick = 0;
        guion = tomas(cual);
        // si ya iba agachado, no cuenta como saltar
        suelto = visto = false;
        yaw = mc.player.getYRot();
        pitch = mc.player.getXRot();
        Entity j = mc.level.getEntity(jefeId);
        ultimoJefe = j == null ? casa.getBottomCenter() : j.position();
        if (j != null) mirar(mc, j);
        // si un monte tapa el árbol por ese lado, se mira desde otro
        giroFuera = 0;
        for (Toma t : guion) if (t.sitio == Sitio.FUERA) {
            for (int i = 0; i < 9; i++) {
                giroFuera = Math.toRadians((i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * 38);
                boolean bien = true;
                for (Toma k : guion) if (k.sitio == Sitio.FUERA) bien &= despejado(mc, punto(k, k.c0), punto(k, k.m0)) && despejado(mc, punto(k, k.c1), punto(k, k.m1));
                if (bien) break;
                if (i == 8) giroFuera = 0;
            }
            break;
        }
    }

    /** De frente al jefe; si por ahí hay pared o columna, desde el centro del salón. */
    private static void mirar(Minecraft mc, Entity j) {
        double antes = giroJefe;
        giroJefe = Math.toRadians(j.getVisualRotationYInDegrees() + 90);
        Vec3 o = j.position().add(0, 2.5, 0), f = o.add(Math.cos(giroJefe) * 9, 0, Math.sin(giroJefe) * 9), c = casa.getBottomCenter().subtract(j.position());
        if (c.horizontalDistance() > 3 && mc.level.clip(new ClipContext(o, f, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() != HitResult.Type.MISS) giroJefe = Math.atan2(c.z, c.x);
        // si se gira, la cámara lo acompaña despacio
        if (visto) giroJefe = antes + Math.IEEEremainder(giroJefe - antes, Math.PI * 2) * 0.12;
        visto = true;
    }

    private static boolean despejado(Minecraft mc, Vec3 p, Vec3 m) {
        // hasta donde empieza la copa o la aldea: lo que estorba es el terreno
        Vec3 d = m.subtract(p), hacia = p.add(d.scale(Math.max(0, 1 - 47 / Math.max(47, d.horizontalDistance()))));
        return mc.level.getBlockState(BlockPos.containing(p)).isAir()
                && mc.level.clip(new ClipContext(p, hacia, ClipContext.Block.VISUAL, ClipContext.Fluid.ANY, mc.player)).getType() == HitResult.Type.MISS;
    }

    static boolean activa() {
        return guion != null;
    }

    private static void acabar() {
        guion = null;
        camara = null;
    }

    private static Vec3 punto(Toma t, double[] p) {
        Vec3 o = casa.getBottomCenter();
        double g = Plano.obtener().puerta();
        if (t.sitio == Sitio.FUERA) g += giroFuera;
        if (t.sitio == Sitio.VETA) {
            Vec3[] q = Salon.veta();
            return o.add(q[0]).add(q[1].scale(p[0])).add(0, p[1], 0);
        }
        if (t.sitio == Sitio.JEFE) {
            if (visto) g = giroJefe;
            o = ultimoJefe;
        }
        return o.add(Math.cos(g) * p[0] - Math.sin(g) * p[2], p[1], Math.sin(g) * p[0] + Math.cos(g) * p[2]);
    }

    static void registrar() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((ClientTickEvent.Post e) -> tick(Minecraft.getInstance()));
        bus.addListener((RenderFrameEvent.Pre e) -> encuadrar(Minecraft.getInstance(), e.getPartialTick().getGameTimeDeltaPartialTick(false)));
        bus.addListener((RenderFrameEvent.Post e) -> {
            if (propia == null) return;
            var mc = Minecraft.getInstance();
            mc.cameraEntity = propia;
            mc.options.setCameraType(vista);
            propia = null;
        });
        bus.addListener((ViewportEvent.ComputeFov e) -> {
            if (activa()) e.setFOV(fov);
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
        // nadie se cruza entre la cámara y el jefe
        bus.addListener((net.neoforged.neoforge.client.event.RenderLivingEvent.Pre<?, ?> e) -> {
            if (!activa() || camara == null || e.getEntity().getId() == jefeId) return;
            if (ahora(tick).sitio == Sitio.JEFE && e.getEntity().distanceToSqr(ultimoJefe) < 200) e.setCanceled(true);
        });
        bus.addListener((RenderHandEvent e) -> {
            if (activa()) e.setCanceled(true);
        });
        // sin marcadores: franjas de cine, fundido en los extremos y cómo saltarla
        bus.addListener((RenderGuiEvent.Pre e) -> {
            if (!activa()) return;
            e.setCanceled(true);
            var g = e.getGuiGraphics();
            float t = tick + e.getPartialTick().getGameTimeDeltaPartialTick(false);
            int w = g.guiWidth(), h = g.guiHeight(), franja = (int) (h * 0.11F * Mth.clamp(Math.min(t / 8, (dura - t) / 8), 0, 1));
            g.fill(0, 0, w, franja, 0xFF000000);
            g.fill(0, h - franja, w, h, 0xFF000000);
            float negro = 0;
            for (Toma s : guion) if (s.ini > 0 || s == guion[0]) negro = Math.max(negro, 1 - Math.abs(t - s.ini) / 5);
            negro = Math.max(negro, 1 - (dura - t) / 6);
            if (negro > 0) g.fill(0, 0, w, h, (int) (Mth.clamp(negro, 0, 1) * 255) << 24);
            var mc = Minecraft.getInstance();
            Component texto = Component.translatable("cinematica.beasts.saltar", mc.options.keyShift.getTranslatedKeyMessage());
            if (t > 12) g.drawString(mc.font, texto, w - mc.font.width(texto) - 8, h - franja / 2 - 4, 0x90FFFFFF);
        });
    }

    private static void tick(Minecraft mc) {
        if (!activa() || mc.isPaused()) return;
        if (mc.level == null || mc.player == null || !mc.player.isAlive() || ++tick >= dura) {
            acabar();
            return;
        }
        suelto |= !mc.options.keyShift.isDown();
        if (tick > 8 && suelto && mc.options.keyShift.isDown()) {
            PacketDistributor.sendToServer(new Red.Saltar(casa));
            acabar();
            return;
        }
        Entity j = mc.level.getEntity(jefeId);
        if (j != null) {
            ultimoJefe = j.position();
            mirar(mc, j);
        }
        // hojas secas que se sueltan de la copa: las del servidor no llegan tan lejos
        if (cual != Salon.CINE_CAPULLO && cual != Salon.CINE_FLORECE) {
            var seca = new BlockParticleOption(ParticleTypes.FALLING_DUST, Bosque.MARCHITAS.get().defaultBlockState());
            var r = mc.level.random;
            for (int i = 0; i < (cual == Salon.CINE_FURIA ? 6 : 22); i++) {
                double g = r.nextDouble() * Math.PI * 2, d = 20 + r.nextDouble() * 27;
                Vec3 p = casa.getBottomCenter().add(Math.cos(g) * d, r.nextDouble() * 34 - 14, Math.sin(g) * d);
                if (i % 3 == 0) mc.level.addAlwaysVisibleParticle(Beasts.HOJILLA.get(), true, p.x, p.y, p.z, 0.05, -0.04, 0.03);
                else mc.level.addAlwaysVisibleParticle(seca, true, p.x, p.y, p.z, 0, 0, 0);
            }
        }
    }

    private static Toma ahora(float t) {
        Toma s = guion[0];
        for (Toma k : guion) if (t >= k.ini) s = k;
        return s;
    }

    private static void encuadrar(Minecraft mc, float parcial) {
        if (!activa() || mc.level == null || mc.player == null) return;
        // el ratón no mueve a quien está mirando
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
        mc.player.yRotO = yaw;
        mc.player.xRotO = pitch;
        float t = tick + parcial;
        Toma s = ahora(t);
        double u = Mth.clamp((t - s.ini) / (s.fin - s.ini), 0, 1);
        u = u * u * (3 - 2 * u) * 0.7 + u * 0.3;
        Vec3 p = punto(s, s.c0).lerp(punto(s, s.c1), u), m = punto(s, s.m0).lerp(punto(s, s.m1), u);
        if (s.sitio != Sitio.FUERA) {
            // ni columna ni pared entre la cámara y lo que enseña
            HitResult h = mc.level.clip(new ClipContext(m, p, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
            if (h.getType() != HitResult.Type.MISS && h.getLocation().distanceTo(m) > 1.5) p = h.getLocation().lerp(m, 0.6 / h.getLocation().distanceTo(m));
        }
        if (s.tiembla > 0) p = p.add(Math.sin(t * 2.9) * s.tiembla, Math.sin(t * 3.7 + 1) * s.tiembla, Math.sin(t * 3.3 + 2) * s.tiembla);
        if (camara == null || camara.level() != mc.level) camara = EntityType.MARKER.create(mc.level);
        Vec3 d = m.subtract(p);
        float y = (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90, x = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
        camara.setPos(p);
        camara.xo = camara.xOld = p.x;
        camara.yo = camara.yOld = p.y;
        camara.zo = camara.zOld = p.z;
        camara.setYRot(y);
        camara.setXRot(x);
        camara.yRotO = y;
        camara.xRotO = x;
        fov = s.fov;
        if (propia == null) {
            propia = mc.cameraEntity;
            vista = mc.options.getCameraType();
        }
        mc.cameraEntity = camara;
        mc.options.setCameraType(CameraType.FIRST_PERSON);
    }
}
