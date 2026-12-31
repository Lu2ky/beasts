package dev.beasts.mundo;

import dev.beasts.Beasts;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Dónde está cada Bosque Muerto: un claro de ceniza de unos 240 bloques de radio alrededor de cada Árbol del Rey Ogro.
 * No es un bioma del reparto normal: se pinta encima, y solo donde el árbol va a salir de verdad, para que siempre quede en el centro.
 */
public final class BosqueMuerto {
    public static final int RADIO = 240;
    /** El borde ondula como mucho esto. */
    private static final int ONDA = 26;
    /** Bajo esta altura las cuevas siguen como siempre. */
    private static final int CUEVAS = 48;
    public static final ResourceKey<Biome> MUERTO = ResourceKey.create(Registries.BIOME, Beasts.id("dead_fairy_forest"));
    public static final ResourceKey<Biome> VIVO = ResourceKey.create(Registries.BIOME, Beasts.id("fairy_forest"));

    /** Lo lleva puesto el reparto de biomas de cada dimensión (ver el mixin). */
    public interface Fuente {
        void beasts$zona(Zona z);

        @javax.annotation.Nullable
        Zona beasts$zona();
    }

    private BosqueMuerto() {
    }

    /** Al crear cada dimensión, antes de generar nada. */
    public static void preparar(ChunkGenerator generador, HolderLookup<StructureSet> conjuntos, RandomState azar, long semilla) {
        if (!(generador.getBiomeSource() instanceof MultiNoiseBiomeSource fuente) || !(fuente instanceof Fuente f)) return;
        f.beasts$zona(null);
        for (var set : conjuntos.listElements().toList()) {
            if (!(set.value().placement() instanceof RandomSpreadStructurePlacement reparto)) continue;
            for (var e : set.value().structures()) {
                if (!(e.structure().value() instanceof ArbolEstructura arbol) || fuente.possibleBiomes().stream().noneMatch(arbol.cuna()::contains)) continue;
                f.beasts$zona(new Zona(generador, fuente, reparto, arbol, azar, semilla));
                generador.refreshFeaturesPerStep();
            }
        }
    }

    @javax.annotation.Nullable
    public static Zona zona(ChunkGenerator g) {
        return g.getBiomeSource() instanceof Fuente f ? f.beasts$zona() : null;
    }

    public static boolean es(Holder<Biome> b) {
        return b.is(MUERTO) || b.is(VIVO);
    }

    /** El borde, con entrantes y salientes. */
    public static double borde(BlockPos centro, double dx, double dz) {
        double g = Math.atan2(dz, dx), f = centro.getX() * 0.013 + centro.getZ() * 0.007;
        return RADIO + ONDA * (0.5 * Math.sin(3 * g + f) + 0.3 * Math.sin(7 * g + f * 2.3) + 0.2 * Math.sin(13 * g - f));
    }

    /** Cuánto falta para el borde, en bloques; negativo, fuera. */
    public static double hondura(BlockPos centro, double x, double z) {
        double dx = x - centro.getX(), dz = z - centro.getZ();
        return borde(centro, dx, dz) - Math.hypot(dx, dz);
    }

    public static final class Zona {
        private final ChunkGenerator generador;
        private final MultiNoiseBiomeSource fuente;
        private final RandomSpreadStructurePlacement reparto;
        private final ArbolEstructura arbol;
        private final RandomState azar;
        private final long semilla;
        private final LevelHeightAccessor alto;
        private final ConcurrentHashMap<Long, Optional<BlockPos>> centros = new ConcurrentHashMap<>();
        private final Set<Holder<Biome>> todos;

        private Zona(ChunkGenerator generador, MultiNoiseBiomeSource fuente, RandomSpreadStructurePlacement reparto, ArbolEstructura arbol, RandomState azar, long semilla) {
            this.generador = generador;
            this.fuente = fuente;
            this.reparto = reparto;
            this.arbol = arbol;
            this.azar = azar;
            this.semilla = semilla;
            alto = LevelHeightAccessor.create(generador.getMinY(), generador.getGenDepth());
            todos = new LinkedHashSet<>(fuente.possibleBiomes());
            todos.add(arbol.muerto());
            todos.add(arbol.vivo());
        }

        public Set<Holder<Biome>> biomas() {
            return todos;
        }

        /** El bioma de verdad, sin el bosque encima. */
        private Holder<Biome> original(int x, int y, int z) {
            return fuente.getNoiseBiome(azar.sampler().sample(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z)));
        }

        private Optional<BlockPos> centro(int rx, int rz) {
            long k = ChunkPos.asLong(rx, rz);
            Optional<BlockPos> c = centros.get(k);
            if (c != null) return c;
            ChunkPos p = reparto.getPotentialStructureChunk(semilla, rx * reparto.spacing(), rz * reparto.spacing());
            c = arbol.cuna().contains(original(p.getMiddleBlockX(), 80, p.getMiddleBlockZ())) ? ArbolEstructura.sitio(p, generador, alto, azar) : Optional.empty();
            centros.put(k, c);
            return c;
        }

        /** El árbol cuyo bosque puede llegar hasta ahí, o null. */
        @javax.annotation.Nullable
        public BlockPos cerca(int x, int z) {
            int lejos = RADIO + ONDA + 4, s = reparto.spacing() * 16;
            for (int rx = Math.floorDiv(x - lejos, s); rx <= Math.floorDiv(x + lejos, s); rx++) for (int rz = Math.floorDiv(z - lejos, s); rz <= Math.floorDiv(z + lejos, s); rz++) {
                Optional<BlockPos> c = centro(rx, rz);
                if (c.isPresent() && Math.hypot(c.get().getX() - x, c.get().getZ() - z) < lejos) return c.get();
            }
            return null;
        }

        /** El bosque más cercano a ese punto buscando por anillos de regiones, o null. */
        @javax.annotation.Nullable
        public BlockPos buscar(int x, int z, int anillos) {
            int s = reparto.spacing() * 16, ox = Math.floorDiv(x, s), oz = Math.floorDiv(z, s);
            for (int a = 0; a <= anillos; a++) for (int i = -a; i <= a; i++) for (int k = -a; k <= a; k++) {
                if (Math.max(Math.abs(i), Math.abs(k)) != a) continue;
                Optional<BlockPos> c = centro(ox + i, oz + k);
                if (c.isPresent()) return c.get();
            }
            return null;
        }

        public Holder<Biome> bioma(int qx, int qy, int qz, Holder<Biome> era) {
            if (qy < QuartPos.fromBlock(CUEVAS) || era.is(net.minecraft.tags.BiomeTags.IS_OCEAN) || era.is(MUERTO)) return era;
            int x = QuartPos.toBlock(qx) + 2, z = QuartPos.toBlock(qz) + 2;
            BlockPos c = cerca(x, z);
            return c != null && hondura(c, x, z) > 0 ? arbol.muerto() : era;
        }

        public Holder<Biome> muerto() {
            return arbol.muerto();
        }

        public Holder<Biome> vivo() {
            return arbol.vivo();
        }
    }
}
