package dev.beasts.mundo;

import dev.beasts.item.Objetos;
import dev.beasts.red.Red;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Optional;

/** El libro que se escribe solo. Cada jugador tiene el suyo: qué páginas ha vivido, cuáles ha leído y adónde le toca ir. */
public final class Cronica {
    /** Los capítulos, en el orden de la historia. Cada uno es un bit. */
    public static final int CENIZA = 0, BELL = 1, ALDEA = 2, FILO = 3, TRONO = 4, DENTRO = 5, VIVE = 6, REINA = 7, FUEGO = 8, METAL = 9, ALAS = 10, CAPITULOS = 11;
    private static final String VIVIDO = "beasts_chronicle", LEIDO = "beasts_chronicle_read", DADO = "beasts_chronicle_given", CASA = "beasts_chronicle_home";

    private Cronica() {
    }

    private static CompoundTag datos(ServerPlayer j) {
        CompoundTag t = j.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        j.getPersistentData().put(Player.PERSISTED_NBT_TAG, t);
        return t;
    }

    public static int vivido(ServerPlayer j) {
        return datos(j).getInt(VIVIDO) | 1;
    }

    /** El primer capítulo sin vivir; CAPITULOS si no queda ninguno. */
    public static int siguiente(int vivido) {
        for (int i = 0; i < CAPITULOS; i++) if ((vivido & 1 << i) == 0) return i;
        return CAPITULOS;
    }

    public static void tick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer j) || j.tickCount % 20 != 7 || j.tickCount < 60 || !j.isAlive() || j.isSpectator()) return;
        CompoundTag t = datos(j);
        if (!t.getBoolean(DADO)) {
            t.putBoolean(DADO, true);
            ItemStack libro = Objetos.CRONICA.get().getDefaultInstance();
            if (!j.getInventory().add(libro)) j.drop(libro, false);
        }
        // en plena escena no se avisa de nada: la página espera a que acabe
        if (Salon.mirando(j) || Cuento.oye(j)) return;
        int antes = vivido(j), ahora = antes | mira(j, t);
        if (ahora == antes) return;
        t.putInt(VIVIDO, ahora);
        if (!lleva(j, s -> s.is(Objetos.CRONICA.get()))) return;
        int nueva = 31 - Integer.numberOfLeadingZeros(ahora & ~antes);
        PacketDistributor.sendToPlayer(j, new Red.Pagina(nueva));
    }

    private static boolean lleva(ServerPlayer j, java.util.function.Predicate<ItemStack> que) {
        return j.getInventory().contains(que);
    }

    /** Lo que se cumple ahora mismo. */
    private static int mira(ServerPlayer j, CompoundTag t) {
        int b = 0;
        if (Cuento.visto(j, Cuento.ENCUENTRO)) b |= 1 << BELL;
        if (Cuento.visto(j, Cuento.REINA)) b |= 1 << REINA | 1 << FUEGO;
        if (lleva(j, s -> Objetos.AFILADAS.values().stream().anyMatch(x -> s.is(x.get())))) b |= 1 << FILO;
        if (lleva(j, s -> s.is(Objetos.RAIGAMBRE_BRUTO.get()) || s.is(Objetos.LINGOTE.get()))) b |= 1 << METAL;
        if (lleva(j, s -> s.is(Objetos.PETO_ALADO.get()))) b |= 1 << ALAS;
        ServerLevel n = j.serverLevel();
        BlockPos casa = n.dimension() == Level.OVERWORLD ? Cuento.casa(n, j.blockPosition()) : null;
        if (casa == null) return b;
        t.putLong(CASA, casa.asLong());
        double lejos = Math.hypot(j.getX() - casa.getX(), j.getZ() - casa.getZ()), alto = j.getY() - casa.getY();
        if (lejos < 42 && alto < -30 && alto > -50) b |= 1 << ALDEA;
        int etapa = Salon.estado(n, casa)[0];
        boolean salon = lejos < 40 && alto > -6 && alto < 30;
        if (salon && etapa >= 1) b |= 1 << TRONO;
        if (salon && etapa >= 4) b |= 1 << DENTRO;
        if (Renacer.ganado(n, casa)) b |= 1 << VIVE;
        // nadie llega al trono sin haber pasado por la aldea, ni ve el bosque vivo sin su rey
        if ((b & 1 << VIVE) != 0) b |= 1 << DENTRO;
        if ((b & 1 << DENTRO) != 0) b |= 1 << BELL | 1 << ALDEA | 1 << FILO | 1 << TRONO;
        if ((b & 1 << TRONO) != 0) b |= 1 << ALDEA;
        return b;
    }

    /** Adónde señala la brújula del libro. Vacío si el paso no es un sitio, o si no se está en ese mundo. */
    private static Optional<BlockPos> meta(ServerPlayer j, int paso) {
        ServerLevel n = j.serverLevel();
        if (n.dimension() != Level.OVERWORLD || paso == ALAS || paso >= CAPITULOS) return Optional.empty();
        CompoundTag t = datos(j);
        BlockPos casa = Cuento.casa(n, j.blockPosition());
        if (casa == null && t.contains(CASA)) casa = BlockPos.of(t.getLong(CASA));
        if (casa == null) {
            var zona = BosqueMuerto.zona(n.getChunkSource().getGenerator());
            BlockPos c = zona == null ? null : zona.buscar(j.getBlockX(), j.getBlockZ(), 8);
            if (c == null) return Optional.empty();
            casa = c.above(Plano.SALON + 1);
        }
        BlockPos pie = casa.below(Plano.SALON + 1);
        if (paso == FILO) return Optional.of(Fragua.mesa(n, casa));
        if (paso == ALDEA) return Optional.of(pie.offset(Plano.hoguera()));
        if (paso == REINA || paso == FUEGO) {
            Vec3 f = Camara.fondo().scale(Camara.ASIENTO);
            return Optional.of(casa.offset((int) f.x, 0, (int) f.z));
        }
        return Optional.of(paso == BELL || paso == METAL ? pie : casa);
    }

    public static void abrir(ServerPlayer j) {
        CompoundTag t = datos(j);
        int vivido = vivido(j) | mira(j, t), leido = t.getInt(LEIDO);
        t.putInt(VIVIDO, vivido);
        t.putInt(LEIDO, vivido);
        int paso = siguiente(vivido);
        PacketDistributor.sendToPlayer(j, new Red.Libro(vivido, leido, j.level().dimension() == Level.OVERWORLD, meta(j, paso)));
    }
}
