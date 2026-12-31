package dev.beasts.mundo;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Optional;

/** Busca un sitio bastante llano y planta ahí el árbol. */
public class ArbolEstructura extends Structure {
    public static final MapCodec<ArbolEstructura> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(settingsCodec(i), RegistryCodecs.homogeneousList(Registries.BIOME).fieldOf("birthplace").forGetter(e -> e.cuna),
            Biome.CODEC.fieldOf("dead").forGetter(e -> e.muerto), Biome.CODEC.fieldOf("alive").forGetter(e -> e.vivo)).apply(i, ArbolEstructura::new));
    private static final DeferredRegister<StructureType<?>> TIPOS = DeferredRegister.create(Registries.STRUCTURE_TYPE, "beasts");
    private static final DeferredRegister<StructurePieceType> PIEZAS = DeferredRegister.create(Registries.STRUCTURE_PIECE, "beasts");
    public static final DeferredHolder<StructureType<?>, StructureType<ArbolEstructura>> TIPO = TIPOS.register("ogre_king_tree", () -> () -> CODEC);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> PIEZA = PIEZAS.register("ogre_king_tree", () -> (StructurePieceType.ContextlessType) ArbolPieza::new);

    private final HolderSet<Biome> cuna;
    private final Holder<Biome> muerto, vivo;

    /** cuna: los biomas donde puede caer; al generarse, a su alrededor pasan a ser el muerto. */
    public ArbolEstructura(StructureSettings ajustes, HolderSet<Biome> cuna, Holder<Biome> muerto, Holder<Biome> vivo) {
        super(ajustes);
        this.cuna = cuna;
        this.muerto = muerto;
        this.vivo = vivo;
    }

    public HolderSet<Biome> cuna() {
        return cuna;
    }

    public Holder<Biome> muerto() {
        return muerto;
    }

    public Holder<Biome> vivo() {
        return vivo;
    }

    public static void registrar(IEventBus bus) {
        TIPOS.register(bus);
        PIEZAS.register(bus);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext c) {
        return sitio(c.chunkPos(), c.chunkGenerator(), c.heightAccessor(), c.randomState()).map(p -> new GenerationStub(p, b -> b.addPiece(new ArbolPieza(p))));
    }

    /** El centro del árbol en ese trozo de mapa, si el terreno es bastante llano. El bosque pregunta lo mismo antes de pintarse. */
    static Optional<BlockPos> sitio(ChunkPos trozo, ChunkGenerator g, LevelHeightAccessor alto, RandomState azar) {
        int x = trozo.getMiddleBlockX(), z = trozo.getMiddleBlockZ();
        int suma = 0, min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
        for (int i = 0; i < 9; i++) {
            double a = i * Math.PI / 4;
            int d = i == 8 ? 0 : 32;
            int h = g.getFirstOccupiedHeight(x + (int) (Math.cos(a) * d), z + (int) (Math.sin(a) * d), Heightmap.Types.WORLD_SURFACE_WG, alto, azar);
            suma += h;
            min = Math.min(min, h);
            max = Math.max(max, h);
        }
        int y = Math.max(suma / 9, g.getSeaLevel());
        return max - min > 14 || y + Plano.ALTO >= alto.getMaxBuildHeight() ? Optional.empty() : Optional.of(new BlockPos(x, y, z));
    }

    @Override
    public StructureType<?> type() {
        return TIPO.get();
    }
}
