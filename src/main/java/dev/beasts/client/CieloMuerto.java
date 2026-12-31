package dev.beasts.client;

import dev.beasts.mundo.BosqueMuerto;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** El cielo se va cubriendo al entrar en el Bosque Muerto y se abre cuando el bosque revive. */
public final class CieloMuerto {
    private static float antes, ahora;

    private CieloMuerto() {
    }

    static void registrar() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick(Minecraft.getInstance()));
    }

    public static float cubierto(float parcial) {
        return Mth.lerp(parcial, antes, ahora);
    }

    private static void tick(Minecraft mc) {
        antes = ahora;
        if (mc.level == null || mc.cameraEntity == null) {
            antes = ahora = 0;
            return;
        }
        // cinco catas: en el mismo borde solo se cubre a medias
        int grises = 0;
        BlockPos p = mc.gameRenderer.getMainCamera().getBlockPosition();
        BlockPos s = new BlockPos(p.getX(), Math.max(p.getY(), 64), p.getZ());
        for (int[] d : new int[][]{{0, 0}, {20, 0}, {-20, 0}, {0, 20}, {0, -20}}) if (mc.level.getBiome(s.offset(d[0], 0, d[1])).is(BosqueMuerto.MUERTO)) grises++;
        float meta = Math.max(0, grises - 1) / 4F * 0.85F;
        ahora = ahora < meta ? Math.min(meta, ahora + 0.012F) : Math.max(meta, ahora - 0.012F);
    }
}
