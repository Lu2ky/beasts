package dev.beasts.mundo;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Las raíces más allá de la aldea: salen de las del tronco y corren por el monte hasta unos 200 bloques.
 * El dibujo visto desde arriba es siempre el mismo; la altura la pone el terreno de cada sitio, columna a columna,
 * así que cada trozo de mapa puede crecer por su cuenta cuando se carga.
 */
final class Raices {
    /** Donde acaba el plano y empieza el monte, hasta dónde llegan y cuántas vetas esconden fuera. */
    static final int DESDE = 43, HASTA = 200, VETAS = 14;
    /** Las raíces de dentro llegan a DESDE en este tick; las de fuera siguen desde ahí. */
    private static final int SALE = 80;

    /** Una columna de raíz: lo que levanta del suelo su centro, lo que mide a cada lado y cuándo brota. */
    private static final class Columna {
        final int x, z;
        double alto = -99, bajo = 99;
        int cuando = Integer.MAX_VALUE;
        boolean veta, lomo;

        Columna(int x, int z) {
            this.x = x;
            this.z = z;
        }
    }

    /** Un bloque por poner, con el tick en que asoma. */
    record Brote(BlockPos donde, BlockState que, int cuando) {
    }

    private static final Map<Long, Columna> TODAS = new HashMap<>();

    private Raices() {
    }

    /** Lo más cerca y lo más lejos que está un trozo de mapa: solo hay raíces entre medias. */
    static List<Long> trozos(BlockPos casa) {
        java.util.Set<Long> l = new java.util.HashSet<>();
        for (Columna c : todas().values()) l.add(ChunkPos.asLong((casa.getX() + c.x) >> 4, (casa.getZ() + c.z) >> 4));
        List<Long> orden = new ArrayList<>(l);
        ChunkPos o = new ChunkPos(casa);
        orden.sort(java.util.Comparator.comparingInt(k -> o.distanceSquared(k)));
        return orden;
    }

    private static synchronized Map<Long, Columna> todas() {
        if (!TODAS.isEmpty()) return TODAS;
        RandomSource r = RandomSource.create(2077);
        for (double[] i : Salon.puntas(DESDE - 3)) {
            // i: dónde está la punta y si es una raíz madre o una rama
            boolean madre = i[2] > 0;
            correr(r, i[0], i[1], Math.atan2(i[1], i[0]), madre ? 3.1 : 2.1, madre ? HASTA - r.nextInt(18) : 85 + r.nextInt(50), 0, madre ? 2 : 1);
        }
        // el metal: cuanto más cerca del árbol, más fácil; en las puntas casi no queda
        List<Columna> l = new ArrayList<>(TODAS.values());
        l.removeIf(c -> c.alto < 1.2);
        l.sort(java.util.Comparator.<Columna>comparingInt(c -> c.x).thenComparingInt(c -> c.z));
        List<Columna> puestas = new ArrayList<>();
        for (int i = 0; i < 60000 && puestas.size() < VETAS && !l.isEmpty(); i++) {
            Columna c = l.get(r.nextInt(l.size()));
            double d = Math.hypot(c.x, c.z);
            if (r.nextDouble() > suerte(d) || puestas.stream().anyMatch(o -> Math.hypot(o.x - c.x, o.z - c.z) < 15)) continue;
            c.veta = true;
            puestas.add(c);
        }
        return TODAS;
    }

    /** De 1 junto al tronco a casi 0 a 200 bloques. */
    static double suerte(double d) {
        double q = Math.max(0, 1 - d / 210);
        return q * q * q;
    }

    private static void correr(RandomSource r, double x, double z, double rumbo, double grosor, double hasta, double andado, int ramas) {
        double d0 = Math.hypot(x, z), f1 = r.nextDouble() * 6.28, f2 = r.nextDouble() * 6.28, proxima = 12 + r.nextInt(14), lado = r.nextBoolean() ? 1 : -1, largo = Math.max(1, hasta - d0);
        for (double a = 0; a < largo * 1.6; a += 0.5) {
            double d = Math.hypot(x, z), queda = 1 - (d - d0) / largo;
            if (queda <= 0) return;
            // serpentea, pero siempre alejándose del árbol
            double fuera = Math.atan2(z, x) + 0.62 * Math.sin(a * 0.13 + f1) + 0.34 * Math.sin(a * 0.31 + f2);
            rumbo += Math.IEEEremainder(fuera - rumbo, Math.PI * 2) * 0.12;
            x += Math.cos(rumbo) * 0.5;
            z += Math.sin(rumbo) * 0.5;
            double radio = Math.max(0.75, grosor * (0.34 + 0.66 * queda)), arco = 0.35 + radio * 0.95 * Math.max(0, Math.sin(a * 0.17 + f2)) * Math.min(1, a / 10);
            pintar(x, z, radio, arco, SALE + (int) (150 * Math.pow(Math.max(0, d - DESDE + 3) / (HASTA - DESDE), 0.85)));
            if (ramas > 0 && a > proxima && queda > 0.2) {
                proxima = a + 22 + r.nextInt(20);
                correr(r, x, z, rumbo + lado * 0.95, radio * 0.72, Math.min(HASTA, d + 24 + r.nextInt(34)), a, ramas - 1);
                lado = -lado;
            }
        }
    }

    private static void pintar(double x, double z, double radio, double arco, int cuando) {
        for (int i = (int) Math.floor(x - radio); i <= x + radio; i++) for (int k = (int) Math.floor(z - radio); k <= z + radio; k++) {
            double q = Math.hypot(i + 0.5 - x, k + 0.5 - z);
            if (q > radio || Math.hypot(i, k) < DESDE - 1) continue;
            double h = Math.sqrt(radio * radio - q * q);
            Columna c = TODAS.computeIfAbsent(ChunkPos.asLong(i, k), n -> new Columna((int) (n & 0xFFFFFFFFL), (int) (n >>> 32)));
            c.lomo |= q < 0.62;
            c.alto = Math.max(c.alto, arco + h);
            c.bajo = Math.min(c.bajo, arco - h);
            c.cuando = Math.min(c.cuando, cuando + (int) (q * 2));
        }
    }

    /** Lo que hay que poner en ese trozo de mapa, ya cargado. Solo ocupa aire, plantas o agua, y solo sobre suelo natural. */
    static List<Brote> crecer(ServerLevel n, LevelChunk trozo, BlockPos casa, boolean vivo) {
        List<Brote> l = new ArrayList<>();
        ChunkPos cp = trozo.getPos();
        for (int x = cp.getMinBlockX(); x <= cp.getMaxBlockX(); x++) for (int z = cp.getMinBlockZ(); z <= cp.getMaxBlockZ(); z++) {
            Columna c = todas().get(ChunkPos.asLong(x - casa.getX(), z - casa.getZ()));
            if (c == null) continue;
            int suelo = suelo(trozo, x, z);
            if (suelo == Integer.MIN_VALUE) continue;
            int de = Math.max(1, (int) Math.ceil(c.bajo)), a = Math.max(de, (int) Math.floor(c.alto + 0.3));
            BlockPos arriba = null;
            for (int y = de; y <= a; y++) {
                BlockPos p = new BlockPos(x, suelo + y, z);
                BlockState hay = trozo.getBlockState(p);
                if (!cabe(hay)) continue;
                // media planta no se queda flotando
                if (hay.getBlock() instanceof DoublePlantBlock) {
                    BlockPos otra = hay.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.LOWER ? p.above() : p.below();
                    if (otra.getY() < suelo + de || otra.getY() > suelo + a) l.add(new Brote(otra, Blocks.AIR.defaultBlockState(), c.cuando));
                }
                l.add(new Brote(p, corteza(p), c.cuando + y - de));
                arriba = p;
            }
            if (arriba == null) continue;
            if (c.lomo) l.add(new Brote(arriba, savia(), c.cuando + a - de + 1));
            // la hierba tapada se volvería tierra: la raíz también ocupa su sitio, y luego se le devuelve
            BlockPos pie = new BlockPos(x, suelo, z);
            if (de == 1 && (trozo.getBlockState(pie).is(Blocks.GRASS_BLOCK) || trozo.getBlockState(pie).is(Ceniza.HIERBA.get()))) l.add(new Brote(pie, Bosque.RAIZ.get().defaultBlockState(), c.cuando));
            if (c.veta) l.add(new Brote(arriba, Bosque.MINERAL.get().defaultBlockState().setValue(Bosque.Mineral.VIVO, vivo), c.cuando + a + 2));
        }
        return l;
    }

    static BlockState savia() {
        return Bosque.RAIZ.get().defaultBlockState().setValue(Bosque.Raiz.SAVIA, true);
    }

    static boolean cabe(BlockState b) {
        return b.isAir() || b.canBeReplaced() || b.is(BlockTags.FLOWERS) || b.is(BlockTags.SMALL_FLOWERS);
    }

    private static BlockState corteza(BlockPos p) {
        return ((p.getX() * 31 + p.getY() * 17 + p.getZ() * 57) * 0x9E3779B9 >>> 28) == 0 ? Blocks.MOSS_BLOCK.defaultBlockState() : Bosque.RAIZ.get().defaultBlockState();
    }

    /** La altura del terreno bajo árboles, plantas y agua. Si lo de abajo lo construyó alguien, ahí no crece nada. */
    private static int suelo(LevelChunk t, int x, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, t.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15), z);
        for (int i = 0; i < 70 && p.getY() > t.getMinBuildHeight(); i++, p.move(0, -1, 0)) {
            BlockState b = t.getBlockState(p);
            if (cabe(b) || !b.getFluidState().isEmpty() || b.is(BlockTags.LOGS) || b.is(BlockTags.LEAVES) || Ceniza.esCopa(b) || b.is(Bosque.RAIZ.get()) || b.is(Bosque.MINERAL.get()) || b.is(Blocks.BROWN_MUSHROOM_BLOCK) || b.is(Blocks.RED_MUSHROOM_BLOCK) || b.is(Blocks.MUSHROOM_STEM)
                    || !b.blocksMotion()) continue;
            return natural(b) ? p.getY() : Integer.MIN_VALUE;
        }
        return Integer.MIN_VALUE;
    }

    private static boolean natural(BlockState b) {
        return b.is(BlockTags.DIRT) || b.is(BlockTags.SAND) || b.is(BlockTags.BASE_STONE_OVERWORLD) || b.is(BlockTags.TERRACOTTA) || b.is(BlockTags.SNOW) || b.is(BlockTags.ICE)
                || b.is(Blocks.GRAVEL) || b.is(Blocks.CLAY) || b.is(Blocks.SANDSTONE) || b.is(Blocks.CALCITE);
    }
}
