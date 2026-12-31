package dev.beasts.mundo;

import dev.beasts.Beasts;
import dev.beasts.entity.Reina;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.PinkPetalsBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * La cámara de la Reina: un nudo de raíces vivo detrás del trono. Se levanta cuando muere el rey y el trono se parte para dejar pasar.
 * Medidas desde el centro del salón: «a» hacia el fondo, «b» de lado, «y» sobre el suelo.
 */
public final class Camara {
    public static final double SALA = 31, ASIENTO = 34.2;
    private static final double RADIO = 6.2;
    private static final int MUDO = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    private Camara() {
    }

    /** Hacia dónde queda la Reina desde el centro del salón. */
    public static Vec3 fondo() {
        double g = Plano.obtener().puerta();
        return new Vec3(-Math.cos(g), 0, -Math.sin(g));
    }

    private static double alto(double r) {
        return 1.2 + 6.4 * Math.sqrt(Math.max(0, 1 - Mth.square(r / (RADIO + 0.6))));
    }

    static void levanta(ServerLevel n, BlockPos casa) {
        Vec3 f = fondo();
        RandomSource azar = RandomSource.create(casa.asLong() + 5);
        int c = (int) Math.ceil(SALA + RADIO + 3);
        for (int x = -c; x <= c; x++) for (int z = -c; z <= c; z++) {
            double a = x * f.x + z * f.z, b = -x * f.z + z * f.x, r = Math.hypot(a - SALA, b), g = Math.atan2(b, a - SALA);
            if (a < 21) continue;
            double pared = RADIO + 2 + 0.4 * Math.sin(g * 5 + 1), cubre = alto(Math.max(0, r - 1.8)) + 1.6;      // la cáscara tapa siempre el escalón de al lado
            boolean paso = a < SALA - 3 && Math.abs(b) < 1.5, tubo = a < SALA - 3 && Math.abs(b) < 2.9;
            for (int y = -3; y <= 10; y++) {
                BlockPos p = casa.offset(x, y, z);
                double techo = alto(r);
                boolean dentro = r < RADIO && y >= 0 && y < techo;
                if (dentro || paso && a > 23.5 && y >= 0 && y < 4) {
                    n.setBlock(p, Blocks.AIR.defaultBlockState(), MUDO);
                    continue;
                }
                double hondo = y < 0 ? r + (-y - 1) * 1.6 : r;
                boolean nudo = hondo < pared && y < cubre && y >= -3, cana = tubo && a > 23.5 && y >= -2 && y < 5;
                if (!nudo && !cana) continue;
                boolean vena = Math.abs(Math.sin(g * 4 + y * 0.35)) < 0.16;
                BlockState s = y == -1 && r < RADIO ? (r < 1.4 || Math.abs(r - 4.4) < 0.5 ? Bosque.SAVIA_FLORIDA.get() : azar.nextInt(4) == 0 ? Blocks.ROOTED_DIRT : Blocks.MOSS_BLOCK).defaultBlockState()
                        : y > 5 && azar.nextInt(3) > 0 ? Bosque.RACIMO.get().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true)
                        : (vena ? Bosque.SAVIA_FLORIDA.get() : azar.nextInt(6) == 0 ? Blocks.MOSS_BLOCK : Blocks.OAK_WOOD).defaultBlockState();
                n.setBlock(p, s, MUDO);
            }
        }
        // lo que ha crecido aquí dentro todo este tiempo
        for (int x = -c; x <= c; x++) for (int z = -c; z <= c; z++) {
            double a = x * f.x + z * f.z, b = -x * f.z + z * f.x, r = Math.hypot(a - SALA, b);
            if (r > RADIO - 0.4) continue;
            BlockPos p = casa.offset(x, 0, z);
            boolean camino = Math.abs(b) < 1.4 && a < ASIENTO + 2;
            if (!camino && n.getBlockState(p).isAir() && azar.nextInt(3) > 0) {
                int q = azar.nextInt(10);
                n.setBlock(p, q < 5 ? Blocks.PINK_PETALS.defaultBlockState().setValue(PinkPetalsBlock.AMOUNT, 1 + azar.nextInt(4)).setValue(PinkPetalsBlock.FACING, Direction.from2DDataValue(azar.nextInt(4)))
                        : (q < 7 ? Blocks.MOSS_CARPET : q < 8 ? Blocks.ALLIUM : q < 9 ? Blocks.WHITE_TULIP : Blocks.FERN).defaultBlockState(), MUDO);
            }
            int y = 1;
            while (y < 10 && n.getBlockState(p.above(y)).isAir()) y++;
            BlockPos t = p.above(y - 1);
            if (y > 4 && y < 10 && r > 1.5 && azar.nextInt(5) == 0) n.setBlock(t, (azar.nextInt(3) == 0 ? Blocks.SPORE_BLOSSOM : Blocks.HANGING_ROOTS).defaultBlockState(), MUDO);
        }
        for (double[] l : new double[][]{{SALA, 0, 3}, {SALA - 3, 2, 2}, {SALA - 3, -2, 2}, {SALA + 1, 4, 3}, {SALA + 1, -4, 3}, {25, 0, 2}}) {
            BlockPos p = sitio(casa, f, l[0], l[1], (int) l[2]);
            if (n.getBlockState(p).isAir()) n.setBlock(p, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 13), MUDO);
        }
        // la raíz maestra: baja desde su asiento, se arrima al tronco y se hunde con él en la tierra
        for (double t = 0; t <= 1; t += 0.012) {
            double a = Mth.lerp(t * t * (3 - 2 * t), SALA, 13), y = -3 - 24 * t, b = 1.6 * Math.sin(t * 5), gordo = 2.1 - 0.5 * t;
            int m = (int) Math.ceil(gordo);
            BlockPos o = sitio(casa, f, a, b, (int) Math.round(y));
            for (int x = -m; x <= m; x++) for (int k = -1; k <= 1; k++) for (int z = -m; z <= m; z++) {
                double d = Math.hypot(x, z);
                if (d > gordo) continue;
                BlockPos p = o.offset(x, k, z);
                BlockState hay = n.getBlockState(p);
                if (!hay.isAir() && !hay.is(net.minecraft.tags.BlockTags.LEAVES) && !hay.canBeReplaced()) continue;
                n.setBlock(p, (Math.floorMod(p.getX() + p.getY() * 2 + p.getZ(), 7) == 0 && d > gordo - 1 ? Bosque.SAVIA_FLORIDA.get() : Blocks.OAK_WOOD).defaultBlockState(), MUDO);
            }
        }
        if (reina(n, casa) == null) {
            Reina r = Beasts.REINA.get().create(n);
            Vec3 p = casa.getBottomCenter().add(f.scale(ASIENTO));
            r.moveTo(p.x, casa.getY(), p.z, (float) Math.toDegrees(Math.atan2(-f.z, -f.x)) - 90, 0);
            n.addFreshEntity(r);
        }
    }

    static Reina reina(ServerLevel n, BlockPos casa) {
        var l = n.getEntitiesOfClass(Reina.class, new AABB(casa).inflate(44, 12, 44));
        return l.isEmpty() ? null : l.get(0);
    }

    private static BlockPos sitio(BlockPos casa, Vec3 f, double a, double b, int y) {
        return casa.offset((int) Math.round(f.x * a - f.z * b), y, (int) Math.round(f.z * a + f.x * b));
    }

    /** El trono se parte por el medio: ancho va de 0 a 1. */
    static void abre(ServerLevel n, BlockPos casa, double ancho) {
        Vec3 f = fondo();
        double medio = 0.35 + 1.25 * ancho;
        for (int x = -26; x <= 26; x++) for (int z = -26; z <= 26; z++) {
            double a = x * f.x + z * f.z, b = Math.abs(-x * f.z + z * f.x);
            if (a < 16.4 || a > 24.6 || b > medio) continue;
            for (int y = 0; y < 4; y++) {
                BlockPos p = casa.offset(x, y, z);
                BlockState hay = n.getBlockState(p);
                if (hay.isAir()) continue;
                n.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, hay), p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0.05);
                n.setBlock(p, Blocks.AIR.defaultBlockState(), MUDO);
            }
            BlockPos s = casa.offset(x, -1, z);
            if (a > 21 && !n.getBlockState(s).isSolid()) n.setBlock(s, Blocks.OAK_WOOD.defaultBlockState(), MUDO);
        }
        Vec3 p = casa.getBottomCenter().add(f.scale(21));
        n.sendParticles(Beasts.DESTELLO.get(), p.x, p.y + 1.6, p.z, 12, 0.7, 1.2, 0.7, 0.04);
    }

    /** Vuelve a cerrar el trono y se lleva a la Reina: al empezar la pelea de cero. */
    static void cierra(ServerLevel n, BlockPos casa) {
        Reina r = reina(n, casa);
        if (r == null) return;
        r.discard();
        Vec3 f = fondo();
        for (int x = -26; x <= 26; x++) for (int z = -26; z <= 26; z++) {
            double a = x * f.x + z * f.z, b = Math.abs(-x * f.z + z * f.x);
            if (a < 16.4 || a > 24.6 || b > 1.7) continue;
            for (int y = 0; y < 4; y++) {
                BlockState s = Plano.obtener().en(x, y + Plano.SALON + 1, z);
                if (s != null) n.setBlock(casa.offset(x, y, z), s, MUDO);
            }
        }
    }
}
