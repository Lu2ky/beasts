package dev.beasts.client;

import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.SelectMusicEvent;
import net.neoforged.neoforge.common.NeoForge;

/** En las cinemáticas no hay música: se apaga antes de la primera palabra y vuelve despacio al terminar. Las piezas siguen corriendo mudas, así no pierden el compás. */
public final class Silencio {
    private static final float SE_VA = 1 / 14F, VUELVE = 1 / 70F;
    private static float nivel = 1;

    private Silencio() {
    }

    static void registrar() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ClientTickEvent.Post e) -> {
            var mc = Minecraft.getInstance();
            if (mc.level == null) nivel = 1;
            else if (!mc.isPaused()) nivel = Math.clamp(nivel + (escena() ? -SE_VA : VUELVE), 0, 1);
        });
        // la música propia del juego no sabe bajar: calla del todo
        NeoForge.EVENT_BUS.addListener((SelectMusicEvent e) -> {
            if (escena()) e.setMusic(null);
        });
    }

    private static boolean escena() {
        return EscenaBell.activa() || Cinematica.activa();
    }

    /** Por cuánto se multiplica el volumen de cualquier música, de 0 a 1. */
    public static float nivel() {
        return nivel * nivel;
    }
}
