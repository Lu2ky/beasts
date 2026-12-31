package dev.beasts.mundo;

import dev.beasts.Beasts;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * El color que vuelve al bosque: un círculo que crece con las raíces desde el árbol. Dentro todo está vivo y fuera todo es ceniza.
 * Solo toca trozos de mapa cargados; los demás se ponen al día cuando alguien llega.
 */
public final class Renacer extends SavedData {
    private static final Factory<Renacer> FABRICA = new Factory<>(Renacer::new, Renacer::leer);
    private static final int MUDO = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private static final int DESDE = 24, LLENO = BosqueMuerto.RADIO + 62;
    /** Bloques por tick de avance y de retirada, y cuántos cambios caben en un tick. */
    private static final double CRECE = 1.05, MUERE = 1.6;
    private static final int TOPE = 5000;

    /** Los trozos de mapa del bosque contados desde el árbol, de cerca a lejos: el color avanza y se retira en orden. */
    private static final int[][] ORDEN;

    static {
        int r = (LLENO >> 4) + 1;
        List<int[]> l = new ArrayList<>();
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) l.add(new int[]{x, z});
        l.sort(Comparator.comparingInt(a -> a[0] * a[0] + a[1] * a[1]));
        ORDEN = l.toArray(int[][]::new);
    }

    private static final class Bosque {
        final BlockPos casa;
        double radio;
        boolean vive, ganado;
        final Set<Long> poblados = new HashSet<>();
        /** Los trozos a medio pintar: sus bloques, de cerca a lejos del árbol, y por cuál van. */
        final Map<Long, Trozo> abiertos = new HashMap<>();
        final Set<Long> aldia = new HashSet<>();

        Bosque(BlockPos casa) {
            this.casa = casa;
        }
    }

    private static final class Trozo {
        final LevelChunk mapa;
        final long[] donde;
        /** La ceniza que había en cada sitio. */
        final BlockState[] era;
        final float[] lejos;
        final float mitad;
        int van;
        boolean pintado, primera = true;

        Trozo(LevelChunk mapa, Map<BlockPos, BlockState> hay, BlockPos casa) {
            this.mapa = mapa;
            List<BlockPos> l = new ArrayList<>(hay.keySet());
            l.sort(Comparator.comparingDouble(p -> dist(casa, p)));
            donde = new long[l.size()];
            lejos = new float[donde.length];
            era = new BlockState[donde.length];
            for (int i = 0; i < donde.length; i++) {
                donde[i] = l.get(i).asLong();
                era[i] = hay.get(l.get(i));
                lejos[i] = dist(casa, l.get(i));
            }
            ChunkPos c = mapa.getPos();
            mitad = (float) Math.hypot(c.getMiddleBlockX() - casa.getX(), c.getMiddleBlockZ() - casa.getZ());
            pintado = mapa.getNoiseBiome(net.minecraft.core.QuartPos.fromBlock(c.getMiddleBlockX()), 20, net.minecraft.core.QuartPos.fromBlock(c.getMiddleBlockZ())).is(BosqueMuerto.VIVO);
        }
    }

    private final Map<BlockPos, Bosque> bosques = new HashMap<>();

    public static Renacer de(ServerLevel n) {
        return n.getDataStorage().computeIfAbsent(FABRICA, "beasts_forests");
    }

    /** El frente no es un círculo perfecto: avanza a lenguas, y lo alto florece un poco después que el suelo. */
    private static float dist(BlockPos casa, BlockPos p) {
        double dx = p.getX() + 0.5 - casa.getX(), dz = p.getZ() + 0.5 - casa.getZ(), g = Math.atan2(dz, dx);
        int h = (p.getX() * 73856093 ^ p.getY() * 19349663 ^ p.getZ() * 83492791) >>> 28;
        return (float) (Math.hypot(dx, dz) + 7 * Math.sin(5 * g + 1) + 4 * Math.sin(11 * g) + h * 0.35 + Math.max(0, p.getY() - casa.getY() + Plano.SALON) * 0.5);
    }

    /** vive: el color avanza; si no, se retira hasta apagarse. */
    static void cambiar(ServerLevel n, BlockPos casa, boolean vive) {
        Renacer s = de(n);
        Bosque b = s.bosques.get(casa);
        if (b == null) {
            if (!vive) return;
            s.bosques.put(casa, b = new Bosque(casa));
        }
        if (b.vive == vive || b.ganado) return;
        b.vive = vive;
        b.aldia.clear();
        s.setDirty();
    }

    /** Muerto el rey, el bosque ya no vuelve atrás. */
    static void ganar(ServerLevel n, BlockPos casa) {
        cambiar(n, casa, true);
        Bosque b = de(n).bosques.get(casa);
        if (b.ganado) return;
        b.ganado = true;
        b.aldia.clear();
        de(n).setDirty();
    }

    /** Si ese punto ya tiene el color de vuelta. */
    public static boolean vivo(ServerLevel n, BlockPos p) {
        for (Bosque b : de(n).bosques.values()) if (b.radio > 0 && dist(b.casa, p) < b.radio) return true;
        return false;
    }

    /** Si su rey ya fue vencido: el bosque se queda vivo para siempre. */
    public static boolean ganado(ServerLevel n, BlockPos casa) {
        Bosque b = de(n).bosques.get(casa);
        return b != null && b.ganado;
    }

    /** Para las comprobaciones. */
    public static double radio(ServerLevel n, BlockPos casa) {
        Bosque b = de(n).bosques.get(casa);
        return b == null ? 0 : b.radio;
    }

    public static void tick(net.neoforged.neoforge.event.tick.LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel n)) return;
        Renacer s = de(n);
        for (Bosque b : s.bosques.values()) s.avanza(n, b);
    }

    private void avanza(ServerLevel n, Bosque b) {
        double antes = b.radio;
        if (b.vive) b.radio = b.radio >= LLENO ? LLENO : Math.max(DESDE, b.radio + CRECE);
        else b.radio = Math.max(0, b.radio - MUERE);
        boolean quieto = antes == b.radio;
        if (!quieto) setDirty();
        if (quieto && n.getGameTime() % 10 != 0 && b.abiertos.isEmpty()) return;
        List<ServerPlayer> gente = n.players();
        if (gente.stream().noneMatch(j -> Math.hypot(j.getX() - b.casa.getX(), j.getZ() - b.casa.getZ()) < LLENO + 400)) {
            b.abiertos.clear();
            b.aldia.clear();
            return;
        }
        int cabe = TOPE, abre = 14;
        List<LevelChunk> teñidos = new ArrayList<>();
        ChunkPos o = new ChunkPos(b.casa);
        for (int i = 0; i < ORDEN.length; i++) {
            int[] q = ORDEN[b.vive ? i : ORDEN.length - 1 - i];
            int x = o.x + q[0], z = o.z + q[1];
            long k = ChunkPos.asLong(x, z);
            double cerca = Math.hypot((x << 4) + 8 - b.casa.getX(), (z << 4) + 8 - b.casa.getZ()) - 24;
            if (cerca > LLENO) continue;
            LevelChunk mapa = n.getChunkSource().getChunkNow(x, z);
            if (mapa == null) {
                b.abiertos.remove(k);
                b.aldia.remove(k);
                continue;
            }
            if (b.aldia.contains(k) && quieto) continue;
            Trozo t = b.abiertos.get(k);
            if (t != null && t.mapa != mapa) t = null;
            if (t == null) {
                // aún no le toca: se da por bueno hasta que el frente se acerque
                if (b.vive && cerca > b.radio && !quieto) continue;
                if (b.aldia.contains(k)) continue;
                // al retirarse, lo de dentro espera a que el frente llegue
                if (!b.vive && cerca + 90 < b.radio) continue;
                if (abre-- <= 0) continue;
                b.abiertos.put(k, t = new Trozo(mapa, buscar(mapa), b.casa));
                // la memoria va dentro del trozo de mapa: se guarda y se carga con él
                if (t.donde.length > 0 && b.vive) Brota.guarda(mapa, t.donde, t.era);
            }
            cabe = pintar(n, b, t, cabe);
            boolean viva = t.mitad < b.radio && b.radio > 0;
            if (viva != t.pintado) {
                t.pintado = viva;
                teñir(n, mapa, viva);
                teñidos.add(mapa);
            }
            boolean hecho = b.vive ? t.van == t.donde.length && viva : t.van == 0 && !viva;
            if (hecho && !t.primera) {
                b.abiertos.remove(k);
                b.aldia.add(k);
                // ya no hay vuelta atrás, o ya se volvió: no hace falta recordar
                if (b.ganado || !b.vive) Brota.olvida(mapa);
                if (b.ganado && b.poblados.add(k) && Math.floorMod(x * 31 + z * 17, 5) == 0) NaturalSpawner.spawnMobsForChunkGeneration(n, BosqueMuerto.zona(n.getChunkSource().getGenerator()) == null ? n.getBiome(b.casa) : BosqueMuerto.zona(n.getChunkSource().getGenerator()).vivo(), mapa.getPos(), n.random);
            }
            if (cabe <= 0) break;
        }
        if (!teñidos.isEmpty()) n.getChunkSource().chunkMap.resendBiomesForChunks(new ArrayList<>(teñidos));
    }

    /** Adelanta o atrasa la marca del trozo hasta el radio. La primera vez repasa los que ya deberían estar hechos. */
    private int pintar(ServerLevel n, Bosque b, Trozo t, int cabe) {
        int meta = b.radio <= 0 ? 0 : Arrays.binarySearch(t.lejos, (float) b.radio);
        if (meta < 0) meta = -meta - 1;
        if (t.primera) {
            for (int i = 0; i < t.donde.length; i++) if (poner(n, t, i, i < meta)) cabe--;
            t.van = meta;
            t.primera = false;
            return cabe;
        }
        BlockPos chispa = null;
        while (t.van < meta && cabe > 0) {
            if (poner(n, t, t.van, true)) {
                cabe--;
                if (n.random.nextInt(34) == 0) chispa = BlockPos.of(t.donde[t.van]);
            }
            t.van++;
        }
        while (t.van > meta && cabe > 0) if (poner(n, t, --t.van, false)) cabe--;
        if (chispa != null) for (ServerPlayer j : n.players()) {
            n.sendParticles(j, Beasts.DESTELLO.get(), true, chispa.getX() + 0.5, chispa.getY() + 1, chispa.getZ() + 0.5, 4, 1.6, 0.8, 1.6, 0.03);
            n.sendParticles(j, Beasts.PETALO.get(), true, chispa.getX() + 0.5, chispa.getY() + 1.4, chispa.getZ() + 0.5, 3, 1.8, 1, 1.8, 0.05);
        }
        return cabe;
    }

    private static boolean poner(ServerLevel n, Trozo t, int i, boolean viva) {
        BlockPos p = BlockPos.of(t.donde[i]);
        BlockState hay = t.mapa.getBlockState(p), era = t.era[i], brota = Brota.vivo(era, p);
        // lo que haya puesto o quitado alguien no se toca
        if (viva ? !hay.is(era.getBlock()) || hay == brota : hay == era || !Brota.sigue(hay, era, p)) return false;
        n.setBlock(p, viva ? brota : era, MUDO);
        return true;
    }

    /** La ceniza de ese trozo: la que se ve y la que ya brotó. */
    private static Map<BlockPos, BlockState> buscar(LevelChunk t) {
        Map<BlockPos, BlockState> l = Brota.recuerda(t);
        LevelChunkSection[] s = t.getSections();
        int x0 = t.getPos().getMinBlockX(), z0 = t.getPos().getMinBlockZ();
        for (int i = 0; i < s.length; i++) {
            if (s[i].hasOnlyAir() || !s[i].maybeHas(b -> b.hasProperty(Ceniza.VIVA))) continue;
            int y0 = SectionPos.sectionToBlockCoord(t.getSectionYFromSectionIndex(i));
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                BlockState b = s[i].getBlockState(x, y, z);
                if (b.hasProperty(Ceniza.VIVA)) l.putIfAbsent(new BlockPos(x0 + x, y0 + y, z0 + z), b.setValue(Ceniza.VIVA, false));
            }
        }
        return l;
    }

    private static void teñir(ServerLevel n, LevelChunk t, boolean viva) {
        BosqueMuerto.Zona zona = BosqueMuerto.zona(n.getChunkSource().getGenerator());
        if (zona == null) return;
        t.fillBiomesFromNoise((x, y, z, m) -> {
            var b = t.getNoiseBiome(x, y, z);
            return BosqueMuerto.es(b) ? viva ? zona.vivo() : zona.muerto() : b;
        }, n.getChunkSource().randomState().sampler());
        t.setUnsaved(true);
    }

    private static Renacer leer(CompoundTag tag, HolderLookup.Provider r) {
        Renacer s = new Renacer();
        for (Tag t : tag.getList("Bosques", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            Bosque b = new Bosque(BlockPos.of(c.getLong("Casa")));
            b.radio = c.getDouble("Radio");
            b.vive = c.getBoolean("Vive");
            b.ganado = c.getBoolean("Ganado");
            for (long k : c.getLongArray("Poblados")) b.poblados.add(k);
            s.bosques.put(b.casa, b);
        }
        return s;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider r) {
        ListTag l = new ListTag();
        for (Bosque b : bosques.values()) {
            CompoundTag c = new CompoundTag();
            c.putLong("Casa", b.casa.asLong());
            c.putDouble("Radio", b.radio);
            c.putBoolean("Vive", b.vive);
            c.putBoolean("Ganado", b.ganado);
            c.putLongArray("Poblados", new ArrayList<>(b.poblados));
            l.add(c);
        }
        tag.put("Bosques", l);
        return tag;
    }
}
