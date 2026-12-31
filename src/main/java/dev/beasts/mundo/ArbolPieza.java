package dev.beasts.mundo;

import dev.beasts.Beasts;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.storage.loot.LootTable;

/** Copia al mundo la parte del plano que toca en cada chunk. */
public class ArbolPieza extends StructurePiece {
    private static final ResourceKey<LootTable> BOTIN = ResourceKey.create(Registries.LOOT_TABLE, Beasts.id("chests/ogre_village"));
    private static final ResourceKey<LootTable> BOTIN_REAL = ResourceKey.create(Registries.LOOT_TABLE, Beasts.id("chests/ogre_king_hall"));
    /** Ancho del talud que une la aldea con el terreno de alrededor. */
    public static final int TALUD = 12;
    private static final int LADO = Plano.R + TALUD;
    private final BlockPos centro;

    public ArbolPieza(BlockPos centro) {
        super(ArbolEstructura.PIEZA.get(), 0, new BoundingBox(centro.getX() - LADO, centro.getY(), centro.getZ() - LADO,
                centro.getX() + LADO, centro.getY() + Plano.ALTO, centro.getZ() + LADO));
        this.centro = centro;
    }

    public ArbolPieza(CompoundTag tag) {
        super(ArbolEstructura.PIEZA.get(), tag);
        centro = BlockPos.of(tag.getLong("Centro"));
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext contexto, CompoundTag tag) {
        tag.putLong("Centro", centro.asLong());
    }

    // Allana la aldea y une su borde con el monte o el agua en pendiente.
    private void talud(WorldGenLevel nivel, BoundingBox caja) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int px = Math.max(caja.minX(), centro.getX() - LADO); px <= Math.min(caja.maxX(), centro.getX() + LADO); px++) {
            for (int pz = Math.max(caja.minZ(), centro.getZ() - LADO); pz <= Math.min(caja.maxZ(), centro.getZ() + LADO); pz++) {
                double fuera = Math.hypot(px - centro.getX(), pz - centro.getZ()) - 44;
                if (fuera > TALUD) continue;
                int margen = (int) Math.round(Math.max(0, fuera) * 1.3);
                int techo = centro.getY() + margen, piso = centro.getY() - margen;
                int cima = centro.getY() + 45;
                while (cima > piso && !esTerreno(nivel.getBlockState(p.set(px, cima, pz)))) cima--;
                if (cima > techo || fuera <= 0) {
                    for (int y = centro.getY() + 45; y > techo; y--) {
                        if (!nivel.isEmptyBlock(p.set(px, y, pz))) nivel.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                    if (fuera > 0) nivel.setBlock(p.set(px, techo, pz), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
                } else if (cima == piso && !esTerreno(nivel.getBlockState(p.set(px, piso, pz)))) {
                    for (int y = piso; y > piso - 40; y--) {
                        if (esTerreno(nivel.getBlockState(p.set(px, y, pz)))) break;
                        nivel.setBlock(p, (y == piso ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
    }

    private static boolean esTerreno(BlockState b) {
        return b.isSolid() && !b.is(BlockTags.LEAVES) && !b.is(BlockTags.LOGS);
    }

    @Override
    public void postProcess(WorldGenLevel nivel, StructureManager gestor, ChunkGenerator generador, RandomSource azar, BoundingBox caja, ChunkPos chunk, BlockPos pivote) {
        Plano plano = Plano.obtener();
        int cx = centro.getX(), cy = centro.getY(), cz = centro.getZ();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        talud(nivel, caja);
        for (int x = Math.max(-Plano.R, caja.minX() - cx); x <= Math.min(Plano.R, caja.maxX() - cx); x++) {
            for (int z = Math.max(-Plano.R, caja.minZ() - cz); z <= Math.min(Plano.R, caja.maxZ() - cz); z++) {
                for (int y = -Plano.BAJO; y <= Plano.ALTO; y++) {
                    BlockState b = plano.en(x, y, z);
                    if (b == null) continue;
                    p.set(cx + x, cy + y, cz + z);
                    if (b.isAir() && nivel.isEmptyBlock(p)) continue;
                    nivel.setBlock(p, b, Block.UPDATE_CLIENTS);
                }
                // cimiento hasta tocar terreno firme
                if (plano.en(x, -Plano.BAJO, z) == null) continue;
                for (int y = -Plano.BAJO - 1; y > -30; y--) {
                    p.set(cx + x, cy + y, cz + z);
                    if (nivel.getBlockState(p).isSolid()) break;
                    nivel.setBlock(p, Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        for (Plano.Cofre c : plano.cofres) {
            p.set(cx + c.x(), cy + c.y(), cz + c.z());
            if (!caja.isInside(p)) continue;
            nivel.setBlock(p, Blocks.CHEST.defaultBlockState(), Block.UPDATE_CLIENTS);
            RandomizableContainer.setBlockEntityLootTable(nivel, azar, p, c.real() ? BOTIN_REAL : BOTIN);
        }
        for (Plano.Vecino v : plano.vecinos) {
            BlockPos donde = BlockPos.containing(cx + v.x(), cy + v.y(), cz + v.z());
            if (!caja.isInside(donde)) continue;
            var mob = v.tipo().get().create(nivel.getLevel());
            if (mob == null) continue;
            mob.moveTo(cx + v.x(), cy + v.y(), cz + v.z(), azar.nextFloat() * 360, 0);
            mob.casa(donde);
            mob.setPersistenceRequired();
            mob.finalizeSpawn(nivel, nivel.getCurrentDifficultyAt(donde), MobSpawnType.STRUCTURE, null);
            nivel.addFreshEntityWithPassengers(mob);
        }
    }
}
