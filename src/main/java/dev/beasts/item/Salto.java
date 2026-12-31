package dev.beasts.item;

import dev.beasts.Beasts;
import dev.beasts.mundo.Cuento;
import dev.beasts.mundo.Salon;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Con las cuatro piezas de Raigambre se salta, como el Rey Renacido, al punto que se mira. Lo decide todo el servidor. */
public final class Salto {
    public static final int ALCANCE = 16, ESPERA = 120;

    private Salto() {
    }

    public static void salta(ServerPlayer j, float giro, float cabeceo) {
        if (!Float.isFinite(giro) || !Float.isFinite(cabeceo) || Armadura.piezas(j) < 4 || !j.isAlive() || j.isSpectator() || j.isPassenger() || j.isSleeping()
                || Salon.mirando(j) || Cuento.oye(j)) return;
        float falta = j.getCooldowns().getCooldownPercent(Objetos.PETO.get(), 0);
        if (falta > 0) {
            j.displayClientMessage(Component.translatable("armadura.beasts.salto_espera", String.valueOf(Mth.ceil(falta * ESPERA / 20))), true);
            return;
        }
        Vec3 a = destino(j, giro, Mth.clamp(cabeceo, -90, 90));
        if (a == null) {
            j.displayClientMessage(Component.translatable("armadura.beasts.salto_no_cabe"), true);
            return;
        }
        // los dos petos comparten la espera: cambiarse de peto no la salta
        j.getCooldowns().addCooldown(Objetos.PETO.get(), ESPERA);
        j.getCooldowns().addCooldown(Objetos.PETO_ALADO.get(), ESPERA);
        remolino(j);
        j.teleportTo(a.x, a.y, a.z);
        j.resetFallDistance();
        j.setDeltaMovement(Vec3.ZERO);
        j.hurtMarked = true;
        remolino(j);
    }

    /** Dónde caen los pies: el punto mirado o, si no cabe, el sitio libre más cercano volviendo por la misma línea. Null si no hay ninguno. */
    private static Vec3 destino(Player j, float giro, float cabeceo) {
        Vec3 ojos = j.getEyePosition(), mira = Vec3.directionFromRotation(cabeceo, giro);
        BlockHitResult r = j.level().clip(new ClipContext(ojos, ojos.add(mira.scale(ALCANCE)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, j));
        Vec3 p = r.getLocation();
        List<Vec3> sitios = new ArrayList<>();
        double alto = j.getEyeHeight();
        if (r.getType() == HitResult.Type.BLOCK) {
            Direction cara = r.getDirection();
            Vec3 fuera = p.add(cara.getStepX() * 0.32, 0, cara.getStepZ() * 0.32);
            if (cara == Direction.UP) sitios.add(p);
            else if (cara == Direction.DOWN) sitios.add(p.subtract(0, j.getBbHeight() + 0.01, 0));
            else for (double baja : new double[]{0, 0.5, 1, alto}) sitios.add(fuera.subtract(0, baja, 0));
        }
        for (double d = ojos.distanceTo(p); d > 1.5; d -= 0.25) sitios.add(ojos.add(mira.scale(d)).subtract(0, alto, 0));
        for (Vec3 s : sitios) {
            if (s.distanceTo(j.position()) < 1.5) continue;
            var caja = j.getDimensions(j.getPose()).makeBoundingBox(s);
            if (caja.minY > j.level().getMinBuildHeight() && j.level().getWorldBorder().isWithinBounds(caja) && j.level().noCollision(j, caja.deflate(1.0E-4))) return s;
        }
        return null;
    }

    private static void remolino(ServerPlayer j) {
        ServerLevel n = j.serverLevel();
        for (int i = 0; i < 36; i++) {
            double g = i * 0.7, h = i / 36.0 * j.getBbHeight();
            n.sendParticles(i % 3 == 0 ? Beasts.PETALO.get() : Beasts.DESTELLO.get(), j.getX() + Math.cos(g) * 0.6, j.getY() + h, j.getZ() + Math.sin(g) * 0.6, 0, -Math.sin(g), 0.4, Math.cos(g), 0.1);
        }
        n.playSound(null, j.getX(), j.getY(), j.getZ(), BuiltInRegistries.SOUND_EVENT.get(Beasts.id("entity.reborn_king.teleport")), SoundSource.PLAYERS, 0.7F, 1.15F);
    }
}
