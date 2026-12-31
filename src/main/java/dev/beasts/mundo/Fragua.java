package dev.beasts.mundo;

import dev.beasts.Beasts;
import dev.beasts.item.MesaAfilado;
import dev.beasts.item.Objetos;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * El cobertizo del afilador, en el sendero de la aldea y mirando a la hoguera, con su mesa de afilado. Se levanta una
 * sola vez por aldea, cuando alguien se acerca, y solo si hay sitio: nunca encima de lo que haya puesto alguien.
 * No va en el {@link Plano} a propósito: así los árboles que ya existían siguen casando con él. El claro elegido es el
 * único por el que no pasan las raíces cuando el árbol florece.
 */
public final class Fragua extends SavedData {
    /** La mesa, desde el pie del árbol. Mira a la hoguera. */
    static final BlockPos MESA = girar(new BlockPos(3, 1, 32));
    private static final int X0 = 0, X1 = 7, Z0 = 29, Z1 = 35;
    private static final Factory<Fragua> FABRICA = new Factory<>(Fragua::new, Fragua::leer);
    private final Map<BlockPos, BlockPos> mesas = new HashMap<>();

    /** Está dibujado abierto al este; en la aldea mira al sur. */
    private static BlockPos girar(BlockPos p) {
        return new BlockPos(22 - (p.getZ() - Z0), p.getY(), 9 + p.getX() - X0);
    }

    static boolean dentro(BlockPos p) {
        return p.getX() >= 22 - (Z1 - Z0) && p.getX() <= 22 && p.getZ() >= 9 && p.getZ() <= 9 + X1 - X0 && p.getY() >= 0 && p.getY() <= 7;
    }

    public static Map<BlockPos, BlockState> plano() {
        Map<BlockPos, BlockState> m = new LinkedHashMap<>();
        for (int x = X0; x <= X1; x++) for (int z = Z0; z <= Z1; z++) {
            int h = Math.floorMod(x * 7 + z * 13 + x * z * 3, 10);
            m.put(new BlockPos(x, 0, z), (h < 4 ? Blocks.COBBLED_DEEPSLATE : h < 7 ? Blocks.MOSSY_COBBLESTONE : h < 9 ? Blocks.COBBLESTONE : Blocks.GRAVEL).defaultBlockState());
            for (int y = 1; y <= 7; y++) m.put(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
        }
        // postes de tronco con cabeza de hueso; los de delante, más altos
        for (int x : new int[]{1, 6}) for (int z : new int[]{30, 34}) {
            int alto = x == 1 ? 4 : 5;
            for (int y = 1; y <= alto; y++) m.put(new BlockPos(x, y, z), Blocks.DARK_OAK_LOG.defaultBlockState());
            if (x == 6) m.put(new BlockPos(7, 4, z), Blocks.BONE_BLOCK.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        }
        for (int z = 31; z <= 33; z++) for (int y = 1; y <= 4; y++) m.put(new BlockPos(1, y, z), (y == 1 ? Blocks.MOSSY_COBBLESTONE : y == 4 ? Blocks.DARK_OAK_PLANKS : Blocks.PACKED_MUD).defaultBlockState());
        // tejado de un agua, con el alero hacia la hoguera
        for (int x = X0; x <= X1; x++) for (int z = Z0; z <= Z1; z++) {
            int medio = 10 + (x + 1) / 3;
            boolean viejo = Math.floorMod(x * 5 + z * 3, 7) == 0;
            m.put(new BlockPos(x, medio / 2, z), (viejo ? Blocks.DARK_OAK_SLAB : Blocks.SPRUCE_SLAB).defaultBlockState().setValue(SlabBlock.TYPE, medio % 2 == 0 ? SlabType.BOTTOM : SlabType.TOP));
        }
        m.put(new BlockPos(3, 1, 32), Objetos.BLOQUE_MESA.get().defaultBlockState().setValue(MesaAfilado.FACING, Direction.EAST));
        // el horno, el yunque gastado, el barril y la piedra de amolar
        m.put(new BlockPos(2, 1, 30), Blocks.BLAST_FURNACE.defaultBlockState().setValue(BlastFurnaceBlock.FACING, Direction.EAST));
        m.put(new BlockPos(2, 2, 30), Blocks.COBBLED_DEEPSLATE_WALL.defaultBlockState());
        m.put(new BlockPos(4, 1, 30), Blocks.DAMAGED_ANVIL.defaultBlockState().setValue(AnvilBlock.FACING, Direction.SOUTH));
        m.put(new BlockPos(2, 1, 34), Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
        m.put(new BlockPos(3, 1, 34), Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
        m.put(new BlockPos(5, 5, 32), Blocks.CHAIN.defaultBlockState());
        m.put(new BlockPos(5, 4, 32), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        Map<BlockPos, BlockState> g = new LinkedHashMap<>();
        m.forEach((p, b) -> g.put(girar(p), b.hasProperty(MesaAfilado.EN_USO) ? b.setValue(MesaAfilado.FACING, Direction.SOUTH) : b.rotate(Rotation.CLOCKWISE_90)));
        return g;
    }

    private static Fragua de(ServerLevel n) {
        return n.getDataStorage().computeIfAbsent(FABRICA, "beasts_forges");
    }

    /** Dónde está la mesa de esa aldea; si aún no se ha pisado, donde nacerá. */
    static BlockPos mesa(ServerLevel n, BlockPos casa) {
        BlockPos m = de(n).mesas.get(casa);
        return m == null ? pie(casa).offset(MESA) : m;
    }

    private static BlockPos pie(BlockPos casa) {
        return casa.below(Plano.SALON + 1);
    }

    public static void tick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer j) || j.tickCount % 60 != 23) return;
        ServerLevel n = j.serverLevel();
        BlockPos casa = n.dimension() == Level.OVERWORLD ? Cuento.casa(n, j.blockPosition()) : null;
        if (casa == null || de(n).mesas.containsKey(casa) || Math.hypot(j.getX() - casa.getX(), j.getZ() - casa.getZ()) > 150) return;
        BlockPos pie = pie(casa);
        if (!n.hasChunksAt(pie.offset(-44, 0, -44), pie.offset(44, 0, 44))) return;
        // que la aldea esté de verdad ahí
        if (!n.structureManager().getStructureWithPieceAt(pie, h -> h.value() instanceof ArbolEstructura).isValid()) return;
        BlockPos m = ya(n, pie);
        if (m == null) m = levantar(n, pie);
        if (m == null) return;      // ni un hueco: se vuelve a mirar más tarde
        de(n).mesas.put(casa, m);
        de(n).setDirty();
    }

    /** Si la aldea ya tiene una, del plano o puesta por alguien. */
    private static BlockPos ya(ServerLevel n, BlockPos pie) {
        if (n.getBlockState(pie.offset(MESA)).is(Objetos.BLOQUE_MESA.get())) return pie.offset(MESA);
        for (BlockPos p : BlockPos.betweenClosed(pie.offset(-42, -1, -42), pie.offset(42, 8, 42))) if (n.getBlockState(p).is(Objetos.BLOQUE_MESA.get())) return p.immutable();
        return null;
    }

    private static boolean libre(ServerLevel n, BlockPos p) {
        BlockState b = n.getBlockState(p);
        return b.isAir() || b.getBlock() instanceof BushBlock && !(b.getBlock() instanceof CropBlock || b.getBlock() instanceof SaplingBlock) || b.is(Blocks.SNOW) || b.canBeReplaced() && b.getFluidState().isEmpty();
    }

    /** Tierra, musgo o sendero: lo que hay en el suelo de la aldea, viva o muerta. */
    private static boolean suelo(BlockState b) {
        return b.is(BlockTags.DIRT) || b.is(Blocks.DIRT_PATH) || b.is(Blocks.GRAVEL) || BuiltInRegistries.BLOCK.getKey(b.getBlock()).getNamespace().equals(Beasts.MODID) && !b.hasBlockEntity();
    }

    private static BlockPos levantar(ServerLevel n, BlockPos pie) {
        var plano = plano();
        boolean cabe = plano.keySet().stream().allMatch(q -> q.getY() == 0 ? suelo(n.getBlockState(pie.offset(q))) : libre(n, pie.offset(q)));
        if (cabe) {
            plano.forEach((q, b) -> n.setBlock(pie.offset(q), b, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
            return pie.offset(MESA);
        }
        // no cabe el cobertizo: al menos la mesa, en el primer claro junto a la hoguera
        for (int r = 8; r < 26; r++) for (int i = 0; i < 48; i++) {
            double g = i * Math.PI / 24;
            BlockPos p = pie.offset(Plano.hoguera()).offset((int) (Math.cos(g) * r), 0, (int) (Math.sin(g) * r));
            if (Math.hypot(p.getX() - pie.getX(), p.getZ() - pie.getZ()) > 39 || !n.getBlockState(p.below()).isFaceSturdy(n, p.below(), Direction.UP)) continue;
            boolean hueco = true;
            for (BlockPos q : BlockPos.betweenClosed(p.offset(-1, 0, -1), p.offset(1, 2, 2))) hueco &= libre(n, q);
            if (!hueco) continue;
            n.setBlock(p, Objetos.BLOQUE_MESA.get().defaultBlockState().setValue(MesaAfilado.FACING, Direction.SOUTH), Block.UPDATE_ALL);
            return p;
        }
        return null;
    }

    private static Fragua leer(CompoundTag tag, HolderLookup.Provider r) {
        Fragua f = new Fragua();
        long[] l = tag.getLongArray("Mesas");
        for (int i = 0; i + 1 < l.length; i += 2) f.mesas.put(BlockPos.of(l[i]), BlockPos.of(l[i + 1]));
        return f;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider r) {
        tag.putLongArray("Mesas", mesas.entrySet().stream().flatMapToLong(e -> java.util.stream.LongStream.of(e.getKey().asLong(), e.getValue().asLong())).toArray());
        return tag;
    }
}
