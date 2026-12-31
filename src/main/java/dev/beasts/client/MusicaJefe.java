package dev.beasts.client;

import dev.beasts.Beasts;
import dev.beasts.entity.BestiaEntity;
import dev.beasts.entity.OgroEntity;
import dev.beasts.entity.ReyHada;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.SelectMusicEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.function.Consumer;

/**
 * La orquesta sigue la pelea: rey, furia, capullo, hada, su furia, el último rayo y victoria.
 * Entre dos piezas con ritmo, el cambio espera a la barra de compás y un redoble lleva hasta ella.
 */
final class MusicaJefe {
    enum Pieza {
        REY_OGRO(1.2), REY_FURIA(4 * 60 / 148.0), CAPULLO(0), REY_HADA(3 * 60 / 156.0), HADA_FURIA(3 * 60 / 186.0), VICTORIA(0), PELIGRO(0);

        /** Segundos entre dos sitios donde se puede cambiar de pieza sin romper el ritmo; 0 si suena una sola vez. */
        final double compas;
        final boolean bucle;

        Pieza(double compas) {
            this.compas = compas;
            this.bucle = compas > 0;
        }

        String id() {
            return "music." + switch (this) {
                case REY_OGRO -> "ogre_king";
                case REY_FURIA -> "ogre_king_fury";
                case CAPULLO -> "cocoon";
                case REY_HADA -> "reborn_king";
                case HADA_FURIA -> "reborn_king_fury";
                case VICTORIA -> "victory";
                case PELIGRO -> "danger";
            };
        }
    }

    /** El salón entero, de pared a pared; el último rayo llega más lejos, y su aviso también. */
    private static final double CERCA = 48, CERCA_FINAL = 64;
    /** El hada rompe el capullo a los 38 ticks de nacer, más la mezcla de entrada de la animación. */
    private static final int ESTALLA = 41;
    private static final int DURA_VICTORIA = 20 * 34;
    /** Lo que tarda el redoble de enlace en llegar a su punto más fuerte. */
    private static final int REDOBLE = 24;

    static Consumer<Pieza> aviso = p -> {
    };
    private static Pieza actual;
    private static Pista pista, enlace;
    private static Pieza siguiente;
    private static int reloj, inicio, cambia;
    private static boolean furia, rematado;
    private static int fin;

    private MusicaJefe() {
    }

    static void registrar() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick(Minecraft.getInstance()));
        // la música normal del juego calla mientras suena la de la pelea
        NeoForge.EVENT_BUS.addListener((SelectMusicEvent e) -> {
            if (actual != null) e.setMusic(null);
        });
    }

    static Pieza actual() {
        return actual;
    }

    static boolean sonando(Minecraft mc) {
        return pista != null && mc.getSoundManager().isActive(pista);
    }

    private static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            pista = enlace = null;
            actual = siguiente = null;
            return;
        }
        if (mc.isPaused()) return;
        reloj++;
        Pieza p = elegir(mc);
        if (p == actual) {
            olvidar();
            return;
        }
        boolean conRitmo = p != null && p.bucle && actual != null && actual.bucle;
        if (conRitmo) {
            if (siguiente != p) {
                olvidar();
                siguiente = p;
                // la primera barra a la que llega entero el redoble
                double compas = actual.compas * 20;
                cambia = inicio + (int) Math.round(Math.ceil((reloj + REDOBLE - inicio) / compas) * compas);
            }
            if (reloj == cambia - REDOBLE) mc.getSoundManager().play(enlace = new Pista("music.transition", false));
            if (reloj < cambia) return;
            siguiente = null;
            enlace = null;
        } else olvidar();
        boolean derrota = p == null && rematado;
        // en la barra o con el golpe final se corta; al alejarse, la música se va despacio
        if (pista != null) pista.apagar(conRitmo ? 3 : derrota ? 4 : p == null ? 50 : p == Pieza.CAPULLO || p == Pieza.REY_HADA ? 8 : 24);
        if (derrota && pista != null) mc.getSoundManager().play(new Pista("music.cutoff", false));
        pista = null;
        actual = p;
        inicio = reloj;
        aviso.accept(p);
        if (p != null) mc.getSoundManager().play(pista = new Pista(p.id(), p.bucle));
    }

    /** Ya no hace falta el cambio que se preparaba. */
    private static void olvidar() {
        if (enlace != null) enlace.apagar(4);
        enlace = null;
        siguiente = null;
    }

    private static Pieza elegir(Minecraft mc) {
        BestiaEntity jefe = null;
        rematado = false;
        for (var e : mc.level.entitiesForRendering()) {
            if (!(e instanceof OgroEntity) && !(e instanceof ReyHada)) continue;
            if (Math.abs(e.getY() - mc.player.getY()) > 20 || e.position().subtract(mc.player.position()).horizontalDistance() > (e instanceof ReyHada h && (h.agonia() || h.isDeadOrDying()) ? CERCA_FINAL : CERCA)) continue;
            if (jefe == null || e instanceof ReyHada) jefe = (BestiaEntity) e;
        }
        if (jefe == null) {
            furia = false;
            // entre que el ogro desaparece y llega el hada puede pasar un instante
            if (actual == Pieza.CAPULLO && --fin > 0 || actual == Pieza.VICTORIA && --fin > 0) return actual;
            return null;
        }
        if (jefe instanceof ReyHada && jefe.isDeadOrDying()) {
            if (actual != Pieza.VICTORIA) fin = DURA_VICTORIA;
            else if (--fin <= 0) return null;
            return Pieza.VICTORIA;
        }
        // cae y jadea en silencio; al ponerse en pie, la orquesta avisa de que viene el último rayo
        if (jefe instanceof ReyHada h && h.agonia()) {
            rematado = true;
            return h.peligro() ? Pieza.PELIGRO : null;
        }
        float vida = jefe.getHealth() / jefe.getMaxHealth();
        if (vida >= 1) furia = false;
        if (vida < 0.5F) furia = true;
        if (jefe instanceof OgroEntity ogro) {
            if (ogro.transformando() > 0) {
                fin = 20;
                return Pieza.CAPULLO;
            }
            // sentado en el trono no hay pelea
            if (ogro.isDeadOrDying() || ogro.sentado()) return null;
            // no empieza hasta que el rey se fija en alguien
            if (actual != Pieza.REY_OGRO && actual != Pieza.REY_FURIA && !ogro.isAggressive()) return null;
            return furia ? Pieza.REY_FURIA : Pieza.REY_OGRO;
        }
        if (jefe.tickCount < ESTALLA) {
            furia = false;
            if (actual == Pieza.CAPULLO) return actual;
        }
        return furia ? Pieza.HADA_FURIA : Pieza.REY_HADA;
    }

    private static final class Pista extends AbstractTickableSoundInstance {
        private int apagando = -1, total;

        Pista(String id, boolean bucle) {
            super(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.get(Beasts.id(id)), SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            looping = bucle;
            attenuation = Attenuation.NONE;
            relative = true;
            volume = Silencio.nivel();
        }

        void apagar(int ticks) {
            apagando = total = ticks;
        }

        @Override
        public void tick() {
            volume = Silencio.nivel();
            if (apagando < 0) return;
            if (--apagando <= 0) stop();
            else volume *= Mth.square((float) apagando / total);
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }
    }
}
