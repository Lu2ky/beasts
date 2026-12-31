package dev.beasts.mundo;

import dev.beasts.entity.BestiaEntity;
import dev.beasts.entity.Guion;
import dev.beasts.entity.Reina;
import dev.beasts.red.Red;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Cuándo aparece la historia: Bell al pisar el Bosque Muerto por primera vez, y la Reina al entrar en su cámara. Cada jugador vive la suya. */
public final class Cuento {
    public static final int ENCUENTRO = 0, REINA = 1;
    /** Lo que tarda en llegar la primera frase. */
    public static final int ANTES = 60;
    private static final String[] MARCA = {"beasts_bell", "beasts_queen"};
    private static final Map<UUID, Long> OYEN = new HashMap<>();

    private Cuento() {
    }

    public static int dura(int escena) {
        return ANTES + (escena == ENCUENTRO ? Guion.DURA_ENCUENTRO : Guion.DURA_REINA);
    }

    /** Mientras escucha, nada le hace daño ni se fija en él. */
    public static boolean oye(ServerPlayer j) {
        Long hasta = OYEN.get(j.getUUID());
        long falta = hasta == null ? 0 : hasta - j.level().getGameTime();
        return falta > 0 && falta < 4000;
    }

    public static boolean visto(ServerPlayer j, int escena) {
        return j.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getBoolean(MARCA[escena]);
    }

    public static void marcar(ServerPlayer j, int escena, boolean si) {
        CompoundTag t = j.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        t.putBoolean(MARCA[escena], si);
        j.getPersistentData().put(Player.PERSISTED_NBT_TAG, t);
    }

    /** El salón del árbol más cercano. */
    public static BlockPos casa(ServerLevel n, BlockPos p) {
        var zona = BosqueMuerto.zona(n.getChunkSource().getGenerator());
        BlockPos c = zona == null ? null : zona.cerca(p.getX(), p.getZ());
        return c == null ? null : c.above(Plano.SALON + 1);
    }

    public static void contar(ServerPlayer j, int escena) {
        BlockPos casa = casa(j.serverLevel(), j.blockPosition());
        if (casa == null) return;
        OYEN.put(j.getUUID(), j.level().getGameTime() + dura(escena) + 20);
        j.stopRiding();
        PacketDistributor.sendToPlayer(j, new Red.Cuenta(casa, escena));
    }

    /** Solo cuenta como vista al acabar o saltarla: si se corta la partida a medias, vuelve a empezar. */
    public static void acaba(ServerPlayer j, int escena) {
        if (!oye(j) || escena < 0 || escena >= MARCA.length) return;
        marcar(j, escena, true);
        OYEN.computeIfPresent(j.getUUID(), (k, v) -> Math.min(v, j.level().getGameTime() + 40));
    }

    public static void tick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer j) || j.tickCount % 10 != 0 || j.tickCount < 60 || j.isSpectator() || !j.isAlive() || oye(j) || Salon.mirando(j)) return;
        ServerLevel n = j.serverLevel();
        if (!visto(j, REINA)) for (Reina r : n.getEntitiesOfClass(Reina.class, j.getBoundingBox().inflate(6.4, 3, 6.4))) if (r.distanceTo(j) < 6.6) {
            contar(j, REINA);
            return;
        }
        if (visto(j, ENCUENTRO) || !j.onGround() || !n.getBiome(j.blockPosition()).is(BosqueMuerto.MUERTO)) return;
        BlockPos casa = casa(n, j.blockPosition());
        // a cielo abierto, unos pasos dentro del bosque y sin nadie peleando cerca
        if (casa == null || j.getY() > casa.getY() - 18 || !n.canSeeSky(j.blockPosition().above()) || BosqueMuerto.hondura(casa, j.getX(), j.getZ()) < 14) return;
        if (j.getLastHurtByMob() != null && j.tickCount - j.getLastHurtByMobTimestamp() < 160 || !n.getEntitiesOfClass(BestiaEntity.class, j.getBoundingBox().inflate(14), b -> b.getTarget() == j).isEmpty()) return;
        contar(j, ENCUENTRO);
    }
}
