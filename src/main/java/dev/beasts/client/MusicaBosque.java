package dev.beasts.client;

import dev.beasts.Beasts;
import dev.beasts.mundo.BosqueMuerto;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.SelectMusicEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * La nana del bosque. Muerto, suena rota y sin parar bajo el cielo gris; vivo, suena entera y en paz, con un rato de silencio entre una vez y otra.
 * Entra despacio, se aparta ante la orquesta del jefe y nunca suenan las dos a la vez.
 */
public final class MusicaBosque {
    /** Lo que se deja oír solo el bosque vivo antes de repetir. */
    private static final int DESCANSO = 20 * 35;
    private static Nana nana;
    private static int descansa;
    private static boolean vivo;

    private MusicaBosque() {
    }

    static void registrar() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener((SelectMusicEvent e) -> {
            if (nana != null || vivo) e.setMusic(null);
        });
    }

    /** Para las pruebas: volumen actual, o -1 si no suena. */
    public static float estado() {
        return nana != null && Minecraft.getInstance().getSoundManager().isActive(nana) ? nana.getVolumen() : -1;
    }

    /** Para las pruebas: cuál de las dos suena. */
    public static String cual() {
        return nana == null ? "nada" : nana.vivo ? "vivo" : "muerto";
    }

    private static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            nana = null;
            vivo = false;
            descansa = 0;
            return;
        }
        if (mc.isPaused()) return;
        boolean jefe = MusicaJefe.actual() != null, muerto = CieloMuerto.cubierto(1) > (nana == null || nana.vivo ? 0.35F : 0.15F);
        if (mc.player.tickCount % 10 == 0) {
            BlockPos p = mc.gameRenderer.getMainCamera().getBlockPosition();
            vivo = mc.level.getBiome(p.atY(Math.max(p.getY(), 64))).is(BosqueMuerto.VIVO);
        }
        if (descansa > 0) descansa--;
        boolean toca = !jefe && (nana == null ? muerto || vivo : nana.vivo ? vivo && !muerto : muerto);
        if (nana != null && nana.edad > 40 && !mc.getSoundManager().isActive(nana)) {
            // la del bosque vivo ha llegado a su final; la otra solo se corta si el juego reinicia el sonido
            if (nana.vivo && toca) descansa = DESCANSO;
            nana = null;
        }
        if (nana == null) {
            if (toca && (muerto || descansa == 0)) mc.getSoundManager().play(nana = new Nana(!muerto));
            else return;
        }
        // diez segundos para llenar el aire, cinco para irse; el jefe no espera
        nana.paso = toca ? 1 / (nana.vivo ? 80F : 200F) : jefe ? -1 / 16F : -1 / 100F;
        if (nana.isStopped()) nana = null;
    }

    private static final class Nana extends AbstractTickableSoundInstance {
        private final boolean vivo;
        private float fuerza, paso;
        private int edad;

        Nana(boolean vivo) {
            super(BuiltInRegistries.SOUND_EVENT.get(Beasts.id(vivo ? "music.fairy_forest" : "music.dead_fairy_forest")), SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            this.vivo = vivo;
            looping = !vivo;
            attenuation = Attenuation.NONE;
            relative = true;
            volume = 0;
        }

        float getVolumen() {
            return volume;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            edad++;
            fuerza = Mth.clamp(fuerza + paso, 0, 1);
            volume = Mth.sin(fuerza * Mth.HALF_PI) * Silencio.nivel();
            if (fuerza <= 0 && paso < 0) stop();
        }
    }
}
