package dev.beasts.mundo;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.beasts.Beasts;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.PinkPetalsBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** En qué bloque de verdad se convierte cada bloque de ceniza al renacer el bosque, y la memoria de lo que había por si hay que volver atrás. */
public final class Brota {
    /** Lo que había en un trozo de mapa: una paleta y, por bloque, x, z, altura y su número en la paleta. */
    public record Memoria(List<BlockState> paleta, int[] datos) {
        static final Codec<Memoria> CODEC = RecordCodecBuilder.create(i -> i.group(BlockState.CODEC.listOf().fieldOf("paleta").forGetter(Memoria::paleta),
                Codec.INT_STREAM.xmap(java.util.stream.IntStream::toArray, Arrays::stream).fieldOf("datos").forGetter(Memoria::datos)).apply(i, Memoria::new));
    }

    private static final DeferredRegister<AttachmentType<?>> DATOS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Beasts.MODID);
    private static final DeferredHolder<AttachmentType<?>, AttachmentType<Memoria>> ERA = DATOS.register("ash_memory", () -> AttachmentType.builder(() -> new Memoria(List.of(), new int[0])).serialize(Memoria.CODEC).build());

    private Brota() {
    }

    public static void registrar(IEventBus bus) {
        DATOS.register(bus);
    }

    /** Tabla hash: cada estado de ceniza y en qué se convierte. Se calcula una vez; lo que varía según el sitio (los pétalos) lleva varios. */
    private static Map<BlockState, BlockState[]> tabla;

    private static synchronized Map<BlockState, BlockState[]> tabla() {
        if (tabla != null) return tabla;
        Map<BlockState, BlockState[]> m = new IdentityHashMap<>();
        for (Block b : BuiltInRegistries.BLOCK) {
            if (!b.defaultBlockState().hasProperty(Ceniza.VIVA)) continue;
            // la madera cenicienta es roble: mismo nombre, mismas piezas
            var id = BuiltInRegistries.BLOCK.getKey(b);
            Block roble = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.withDefaultNamespace(id.getPath().replace("ashen_", "oak_"))).filter(r -> id.getPath().contains("ashen_")).orElse(null);
            for (BlockState era : b.getStateDefinition().getPossibleStates()) m.put(era, brotes(era, b, roble));
        }
        return tabla = m;
    }

    private static BlockState[] brotes(BlockState era, Block b, Block roble) {
        if (b == Ceniza.CAPA.get()) {
            BlockState[] l = new BlockState[16];
            for (int i = 0; i < 16; i++) l[i] = Blocks.PINK_PETALS.defaultBlockState().setValue(PinkPetalsBlock.AMOUNT, 1 + i % 4).setValue(PinkPetalsBlock.FACING, Direction.from2DDataValue(i / 4));
            return l;
        }
        BlockState v;
        if (b == Ceniza.HIERBA.get()) v = Blocks.GRASS_BLOCK.defaultBlockState();
        else if (b == Ceniza.TIERRA.get()) v = Blocks.DIRT.defaultBlockState();
        else if (b == Ceniza.HOJAS.get()) v = (era.getValue(Ceniza.FLOR) ? Blocks.CHERRY_LEAVES : Blocks.OAK_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT, true).setValue(LeavesBlock.DISTANCE, 1);
        else if (b == Ceniza.PLANTA.get()) v = (switch (era.getValue(Ceniza.MATA)) {
            case HIERBA -> Blocks.SHORT_GRASS;
            case HELECHO -> Blocks.FERN;
            case ROSA -> Blocks.PINK_TULIP;
            case BLANCA -> Blocks.WHITE_TULIP;
            case VIOLETA -> Blocks.ALLIUM;
        }).defaultBlockState();
        else if (b == Ceniza.RAMA.get()) v = iguala(era, Blocks.OAK_FENCE.defaultBlockState());
        else if (roble != null) v = iguala(era, roble.defaultBlockState());
        // lo que no existe en el juego (la estatua, los dibujos) solo cambia de estado
        else v = era.setValue(Ceniza.VIVA, true);
        return new BlockState[]{v};
    }

    /** Las propiedades que comparten los dos bloques: hacia dónde mira, a qué se une, qué mitad es. */
    private static BlockState iguala(BlockState era, BlockState v) {
        for (Property<?> q : era.getProperties()) if (v.hasProperty(q)) v = copia(era, v, q);
        return v;
    }

    static BlockState vivo(BlockState era, BlockPos p) {
        BlockState[] l = tabla().get(era);
        return l.length == 1 ? l[0] : l[((p.getX() * 73856093 ^ p.getZ() * 83492791) >>> 7) % l.length];
    }

    private static <T extends Comparable<T>> BlockState copia(BlockState de, BlockState a, Property<T> q) {
        return a.setValue(q, de.getValue(q));
    }

    /** Si lo que hay sigue siendo lo que brotó de esa ceniza. El césped tapado se vuelve tierra y a la tierra le crece césped: también vale. */
    static boolean sigue(BlockState hay, BlockState era, BlockPos p) {
        return hay.is(vivo(era, p).getBlock()) || era.is(Ceniza.HIERBA.get()) && hay.is(Blocks.DIRT) || era.is(Ceniza.TIERRA.get()) && hay.is(Blocks.GRASS_BLOCK);
    }

    static Map<BlockPos, BlockState> recuerda(LevelChunk t) {
        Map<BlockPos, BlockState> l = new HashMap<>();
        if (!t.hasData(ERA)) return l;
        Memoria m = t.getData(ERA);
        int x0 = t.getPos().getMinBlockX(), z0 = t.getPos().getMinBlockZ();
        for (int d : m.datos) l.put(new BlockPos(x0 + (d & 15), (d >> 8 & 1023) + t.getMinBuildHeight(), z0 + (d >> 4 & 15)), m.paleta.get(d >>> 18));
        return l;
    }

    static void guarda(LevelChunk t, long[] donde, BlockState[] era) {
        List<BlockState> paleta = new ArrayList<>();
        Map<BlockState, Integer> cual = new HashMap<>();
        int[] l = new int[donde.length];
        for (int i = 0; i < l.length; i++) {
            int k = cual.computeIfAbsent(era[i], s -> {
                paleta.add(s);
                return paleta.size() - 1;
            });
            l[i] = BlockPos.getX(donde[i]) & 15 | (BlockPos.getZ(donde[i]) & 15) << 4 | BlockPos.getY(donde[i]) - t.getMinBuildHeight() << 8 | k << 18;
        }
        t.setData(ERA, new Memoria(paleta, l));
        t.setUnsaved(true);
    }

    static void olvida(LevelChunk t) {
        if (t.hasData(ERA)) t.removeData(ERA);
        t.setUnsaved(true);
    }
}
