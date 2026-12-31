package dev.beasts.mundo;

import dev.beasts.Beasts;
import dev.beasts.entity.HadaArraigada;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Planta el Bosque Muerto, trozo a trozo: ceniza en el suelo, el arroyo parado, los árboles que quisieron huir, las estatuas y las casas vacías. */
public class Arboleda extends Feature<NoneFeatureConfiguration> {
    private static final DeferredRegister<Feature<?>> RASGOS = DeferredRegister.create(Registries.FEATURE, Beasts.MODID);
    static final DeferredHolder<Feature<?>, Arboleda> RASGO = RASGOS.register("dead_fairy_forest", Arboleda::new);
    private static final ResourceKey<LootTable> BOTIN = ResourceKey.create(Registries.LOOT_TABLE, Beasts.id("chests/fairy_house"));
    /** Dentro manda el plano de la aldea y su talud. */
    private static final int ALDEA = Plano.R + ArbolPieza.TALUD;
    private static final int CASAS = 7;

    private Arboleda() {
        super(NoneFeatureConfiguration.CODEC);
    }

    public static void registrar(IEventBus bus) {
        RASGOS.register(bus);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> x) {
        WorldGenLevel n = x.level();
        BosqueMuerto.Zona zona = BosqueMuerto.zona(x.chunkGenerator());
        int x0 = x.origin().getX() & ~15, z0 = x.origin().getZ() & ~15;
        BlockPos c = zona == null ? null : zona.cerca(x0 + 8, z0 + 8);
        if (c == null) return false;
        RandomSource r = x.random();
        for (int i = 0; i < 16; i++) for (int k = 0; k < 16; k++) suelo(n, c, x0 + i, z0 + k, r);
        double d = Math.hypot(x0 + 8 - c.getX(), z0 + 8 - c.getZ());
        if (d < ALDEA - 12) return true;
        List<int[]> ocupado = new ArrayList<>();
        casas(n, c, x0, z0, ocupado);
        for (int i = 0; i < 7; i++) {
            int px = x0 + r.nextInt(16), pz = z0 + r.nextInt(16);
            double dist = Math.hypot(px - c.getX(), pz - c.getZ()), h = BosqueMuerto.hondura(c, px, pz);
            if (dist < ALDEA + 5 || h < 5 || arroyo(c, px, pz) < 4 || junto(ocupado, px, pz, 5.2) || enCasa(c, px, pz)) continue;
            // hacia el borde se va aclarando
            if (h < 40 && r.nextInt(40) > h) continue;
            BlockPos p = firme(n, px, pz);
            if (p == null) continue;
            int q = r.nextInt(100);
            boolean ok = q < 25 ? grueso(n, p, c, r) : q < 78 ? delgado(n, p, c, r) : q < 90 ? partido(n, p, r) : caido(n, p, r);
            if (ok) ocupado.add(new int[]{px, pz, q < 25 ? 3 : 1});
        }
        // las que no llegaron a tiempo, en grupos de una a tres y siempre de espaldas al árbol
        if (r.nextFloat() < (d < 120 ? 0.42F : 0.2F)) {
            int px = x0 + 3 + r.nextInt(10), pz = z0 + 3 + r.nextInt(10);
            for (int i = 1 + r.nextInt(3); i > 0; i--) {
                int ex = px + r.nextInt(5) - 2, ez = pz + r.nextInt(5) - 2;
                if (Math.hypot(ex - c.getX(), ez - c.getZ()) < ALDEA + 3 || BosqueMuerto.hondura(c, ex, ez) < 12 || arroyo(c, ex, ez) < 2.6 || junto(ocupado, ex, ez, 2) || enCasa(c, ex, ez)) continue;
                BlockPos p = firme(n, ex, ez);
                if (p == null || !libre(n.getBlockState(p.above())) || !libre(n.getBlockState(p.above(2)))) continue;
                Direction mira = Direction.getNearest(ex - c.getX(), 0, ez - c.getZ());
                poner(n, p.above(), Ceniza.HADA.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, r.nextInt(4) == 0 ? mira.getClockWise() : mira).setValue(Ceniza.POSE, r.nextInt(4)));
                ocupado.add(new int[]{ex, ez, 1});
            }
        }
        return true;
    }

    private static boolean junto(List<int[]> l, int x, int z, double cuanto) {
        for (int[] o : l) if (Math.hypot(o[0] - x, o[1] - z) < cuanto + o[2] * 0.6) return true;
        return false;
    }

    // ---------- el suelo ----------

    private static boolean libre(BlockState b) {
        return b.isAir() || b.canBeReplaced() && b.getFluidState().isEmpty();
    }

    private static boolean tierra(BlockState b) {
        return b.is(Blocks.DIRT) || b.is(Blocks.COARSE_DIRT) || b.is(Blocks.PODZOL) || b.is(Blocks.ROOTED_DIRT) || b.is(Blocks.SAND) || b.is(Blocks.CLAY) || b.is(Blocks.PACKED_MUD) || b.is(Blocks.MUD);
    }

    /** Por dónde bajaba el agua: distancia de ese punto al centro del arroyo. */
    static double arroyo(BlockPos c, double x, double z) {
        double dx = x + 0.5 - c.getX(), dz = z + 0.5 - c.getZ(), d = Math.hypot(dx, dz), f = c.getX() * 0.37 + c.getZ() * 0.11;
        if (d < ALDEA + 1 || d > BosqueMuerto.RADIO - 14) return 99;
        double g = f + 0.42 * Math.sin(d * 0.028 + f) + 0.1 * Math.sin(d * 0.09 + f * 2);
        double v = Math.IEEEremainder(Math.atan2(dz, dx) - g, Math.PI * 2);
        return Math.abs(v) > 1 ? 99 : Math.abs(Math.sin(v)) * d;
    }

    private static void suelo(WorldGenLevel n, BlockPos c, int x, int z, RandomSource r) {
        double h = BosqueMuerto.hondura(c, x, z), d = Math.hypot(x - c.getX(), z - c.getZ());
        // el color se va perdiendo a manchas en los últimos bloques
        if (h < 0 || h < 12 && r.nextDouble() * 12 > h) return;
        boolean aldea = d < ALDEA;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, n.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), z);
        boolean junto = arroyo(c, x, z) < 4;
        BlockPos arriba = null;
        for (int i = 0; i < (aldea ? 90 : 34) && p.getY() > n.getMinBuildHeight(); i++, p.move(0, -1, 0)) {
            BlockState b = n.getBlockState(p);
            boolean hierba = b.is(Blocks.GRASS_BLOCK);
            if (!hierba && !tierra(b)) {
                if (arriba != null && !b.isAir()) break;
                // las plantas de la aldea también se quemaron
                if (aldea && (b.is(Blocks.FERN) || b.is(Blocks.SHORT_GRASS) || b.is(Blocks.BROWN_MUSHROOM))) n.setBlock(p, Ceniza.PLANTA.get().defaultBlockState().setValue(Ceniza.MATA, b.is(Blocks.FERN) ? Ceniza.Mata.HELECHO : Ceniza.Mata.HIERBA), 2);
                if (!aldea && b.isSolid() && !b.is(BlockTags.LEAVES) && !b.is(BlockTags.LOGS)) break;
                continue;
            }
            if (hierba) n.setBlock(p, Ceniza.HIERBA.get().defaultBlockState(), 2);
            else if (asoma(n, p) || junto && arriba != null && p.getY() > arriba.getY() - 4) n.setBlock(p, Ceniza.TIERRA.get().defaultBlockState(), 2);
            if (arriba == null) arriba = p.immutable();
            else if (p.getY() < arriba.getY() - 9) break;
        }
        if (aldea || arriba == null) return;
        BlockPos a = arriba.above();
        if (!libre(n.getBlockState(a)) || !n.getBlockState(arriba).is(Ceniza.HIERBA.get()) && !n.getBlockState(arriba).is(Ceniza.TIERRA.get())) return;
        double cauce = arroyo(c, x, z);
        double ancho = 1.5 + 0.5 * Math.sin(d * 0.13);
        if (cauce < ancho && h > 14) {
            // agua del propio juego, solo donde la orilla la sujeta: gris o azul según el bioma
            boolean cabe = true;
            for (Direction l : Direction.Plane.HORIZONTAL) {
                BlockPos v = arriba.relative(l);
                cabe &= n.getBlockState(v).isSolid() || arroyo(c, v.getX(), v.getZ()) < ancho;
            }
            n.setBlock(arriba, (cabe ? Blocks.WATER : Ceniza.TIERRA.get()).defaultBlockState(), 2);
            if (n.getBlockState(arriba.below()).isSolid()) n.setBlock(arriba.below(), Ceniza.TIERRA.get().defaultBlockState(), 2);
            return;
        }
        if (cauce < ancho + 1.3) {
            n.setBlock(arriba, Ceniza.TIERRA.get().defaultBlockState(), 2);
            return;
        }
        // manchas de hierba seca, flores donde hubo claros, y ceniza amontonada
        double m = Math.sin(x * 0.11 + z * 0.05) + Math.sin(z * 0.13 - x * 0.04) + Math.sin((x + z) * 0.29) * 0.5;
        int q = r.nextInt(100);
        if (q < (m > 0.7 ? 30 : 11)) {
            Ceniza.Mata mata = m > 1.1 && q < 16 ? Ceniza.Mata.values()[2 + Math.floorMod((x >> 3) * 7 + (z >> 3) * 13 + r.nextInt(2), 3)] : r.nextInt(3) == 0 ? Ceniza.Mata.HELECHO : Ceniza.Mata.HIERBA;
            n.setBlock(a, Ceniza.PLANTA.get().defaultBlockState().setValue(Ceniza.MATA, mata), 2);
        } else if (q > (m < -0.9 ? 62 : 92)) n.setBlock(a, Ceniza.CAPA.get().defaultBlockState(), 2);
    }

    private static boolean asoma(WorldGenLevel n, BlockPos p) {
        for (Direction d : Direction.values()) if (!n.getBlockState(p.relative(d)).isSolid()) return true;
        return false;
    }

    /** El bloque de suelo de ceniza de esa columna, o null si ahí no puede crecer nada. */
    private static BlockPos firme(WorldGenLevel n, int x, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, n.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), z);
        for (int i = 0; i < 6; i++, p.move(0, -1, 0)) {
            BlockState b = n.getBlockState(p);
            if (libre(b)) continue;
            return b.is(Ceniza.HIERBA.get()) || b.is(Ceniza.TIERRA.get()) || b.is(Blocks.GRASS_BLOCK) || b.is(Blocks.DIRT) ? p.immutable() : null;
        }
        return null;
    }

    private static void poner(WorldGenLevel n, BlockPos p, BlockState s) {
        if (n.ensureCanWrite(p)) n.setBlock(p, s, 2);
    }

    // ---------- los árboles ----------

    /** Un árbol entero en el aire antes de copiarlo al mundo: así las ramas saben con quién se unen. */
    private static final class Copa {
        final Map<BlockPos, BlockState> todo = new LinkedHashMap<>();
        final RandomSource r;
        final boolean rosa;

        Copa(RandomSource r) {
            this.r = r;
            rosa = r.nextInt(5) < 2;
        }

        void madera(BlockPos p, Direction.Axis eje) {
            todo.put(p, eje == null ? Ceniza.LENO.get().defaultBlockState() : Ceniza.TRONCO.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, eje));
        }

        void rama(BlockPos p) {
            BlockState hay = todo.get(p);
            if (hay == null || hay.is(Ceniza.HOJAS.get())) todo.put(p, Ceniza.RAMA.get().defaultBlockState());
        }

        /** Sale de p hacia ese rumbo, a escalones de un solo eje para que no quede ningún trozo suelto. Devuelve la punta. */
        BlockPos crece(BlockPos p, double rumbo, double sube, int largo, int gordo) {
            double x = p.getX() + 0.5, y = p.getY() + 0.5, z = p.getZ() + 0.5;
            BlockPos q = p;
            for (int i = 0; i < largo; i++) {
                rumbo += (r.nextDouble() - 0.5) * 0.7;
                x += Math.cos(rumbo);
                z += Math.sin(rumbo);
                y += sube + (r.nextDouble() - 0.5) * 0.5;
                BlockPos meta = BlockPos.containing(x, y, z);
                while (!q.equals(meta)) {
                    int dx = meta.getX() - q.getX(), dy = meta.getY() - q.getY(), dz = meta.getZ() - q.getZ();
                    Direction.Axis eje = dx != 0 && Math.abs(dx) >= Math.abs(dz) ? Direction.Axis.X : dz != 0 ? Direction.Axis.Z : Direction.Axis.Y;
                    q = q.offset(eje == Direction.Axis.X ? Mth.sign(dx) : 0, eje == Direction.Axis.Y ? Mth.sign(dy) : 0, eje == Direction.Axis.Z ? Mth.sign(dz) : 0);
                    if (i < gordo) madera(q, eje);
                    else rama(q);
                }
                // un brote de lado de vez en cuando
                if (i > 0 && i < largo - 1 && r.nextInt(3) == 0) {
                    Direction l = Direction.fromYRot(Math.toDegrees(rumbo) + (r.nextBoolean() ? 0 : 180));
                    rama(q.relative(l));
                    if (r.nextBoolean()) rama(q.relative(l).above());
                }
            }
            return q;
        }

        void hojas(BlockPos c, double radio) {
            int R = Mth.ceil(radio);
            for (int x = -R; x <= R; x++) for (int y = -R; y <= R; y++) for (int z = -R; z <= R; z++) {
                double d = Math.sqrt(x * x + y * y * 1.7 + z * z) + r.nextDouble() * 0.7;
                if (d > radio) continue;
                BlockPos p = c.offset(x, y, z);
                boolean seca = d < 1.9 && r.nextInt(9) == 0;
                todo.putIfAbsent(p, Ceniza.HOJAS.get().defaultBlockState().setValue(Ceniza.SECA, seca).setValue(Ceniza.FLOR, rosa ? r.nextInt(12) > 0 : r.nextInt(16) == 0));
            }
        }

        void copiar(WorldGenLevel n) {
            for (var e : todo.entrySet()) {
                BlockPos p = e.getKey();
                BlockState s = e.getValue(), hay = n.ensureCanWrite(p) ? n.getBlockState(p) : null;
                if (hay == null || !libre(hay) && !s.isAir() && !(s.is(Ceniza.TRONCO.get()) || s.is(Ceniza.LENO.get()))) continue;
                if (!libre(hay) && !Ceniza.esCopa(hay) && !hay.is(Ceniza.HIERBA.get()) && !hay.is(Ceniza.TIERRA.get()) && !hay.is(Ceniza.PLANTA.get()) && !hay.is(Ceniza.CAPA.get()) && !tierra(hay)) continue;
                if (s.is(Ceniza.HOJAS.get()) && !hay.isAir()) continue;
                if (s.is(Ceniza.RAMA.get())) for (Direction d : Direction.values()) {
                    BlockState v = todo.get(p.relative(d));
                    s = s.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d), v != null && (v.is(Ceniza.RAMA.get()) || v.is(Ceniza.TRONCO.get()) || v.is(Ceniza.LENO.get())));
                }
                n.setBlock(p, s, 2);
            }
        }
    }

    /** Hacia fuera, como si hubiera querido salir corriendo. */
    private static double huye(BlockPos p, BlockPos c, RandomSource r) {
        return Math.atan2(p.getZ() - c.getZ(), p.getX() - c.getX()) + (r.nextDouble() - 0.5) * 0.9;
    }

    private static boolean delgado(WorldGenLevel n, BlockPos p, BlockPos c, RandomSource r) {
        Copa a = new Copa(r);
        double rumbo = huye(p, c, r), cae = 0.12 + r.nextDouble() * 0.3, fx = 0, fz = 0;
        int alto = 6 + r.nextInt(6);
        BlockPos q = p;
        for (int y = 1; y <= alto; y++) {
            q = q.above();
            a.madera(q, Direction.Axis.Y);
            // se tuerce cada vez más según sube
            fx += Math.cos(rumbo) * cae * y / alto * 1.6;
            fz += Math.sin(rumbo) * cae * y / alto * 1.6;
            for (int k = 0; k < 2; k++) {
                boolean ex = Math.abs(fx) >= Math.abs(fz);
                double f = ex ? fx : fz;
                if (Math.abs(f) < 1) break;
                q = ex ? q.offset(Mth.sign(f), 0, 0) : q.offset(0, 0, Mth.sign(f));
                if (ex) fx -= Mth.sign(f);
                else fz -= Mth.sign(f);
                a.madera(q, null);
            }
            if (y > alto * 0.45 && r.nextInt(3) == 0) a.hojas(a.crece(q, rumbo + (r.nextBoolean() ? 1.3 : -1.3) + r.nextDouble() - 0.5, 0.45, 2 + r.nextInt(3), 0), 2.3);
        }
        int puntas = 2 + r.nextInt(3);
        for (int i = 0; i < puntas; i++) a.hojas(a.crece(q, rumbo + (i - (puntas - 1) / 2.0) * 1.15, 0.65, 3 + r.nextInt(3), 0), 2.5 + r.nextDouble() * 0.7);
        a.hojas(q.above(), 2.6);
        // raíces al aire
        for (int i = 0; i < 2; i++) a.rama(p.above().relative(Direction.Plane.HORIZONTAL.getRandomDirection(r)));
        a.copiar(n);
        return true;
    }

    /** Los viejos. En algunos queda un hueco, y en el hueco alguien. */
    private static boolean grueso(WorldGenLevel n, BlockPos p, BlockPos c, RandomSource r) {
        for (int[] e : new int[][]{{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) {
            BlockPos v = firme(n, p.getX() + e[0], p.getZ() + e[1]);
            if (v == null || Math.abs(v.getY() - p.getY()) > 2) return false;
        }
        Copa a = new Copa(r);
        double rumbo = huye(p, c, r), cae = 0.05 + r.nextDouble() * 0.12, fx = 0, fz = 0;
        int alto = 11 + r.nextInt(6);
        Direction frente = Direction.Plane.HORIZONTAL.getRandomDirection(r);
        boolean hada = r.nextInt(10) < 4;
        BlockPos q = p;
        for (int y = -2; y <= alto; y++) {
            q = new BlockPos(q.getX(), p.getY() + y, q.getZ());
            boolean fino = y > alto * 0.62;
            for (int i = -1; i <= 1; i++) for (int k = -1; k <= 1; k++) {
                boolean esquina = i != 0 && k != 0;
                if (fino ? i != 0 && k != 0 || i + k < 0 : esquina && y > 4 && r.nextInt(3) > 0) continue;
                a.madera(q.offset(i, 0, k), esquina || r.nextInt(5) == 0 ? null : Direction.Axis.Y);
            }
            if (y > 5) {
                fx += Math.cos(rumbo) * cae * y / alto * 1.6;
                fz += Math.sin(rumbo) * cae * y / alto * 1.6;
                if (Math.abs(fx) >= 1) {
                    q = q.offset(Mth.sign(fx), 0, 0);
                    fx -= Mth.sign(fx);
                }
                if (Math.abs(fz) >= 1) {
                    q = q.offset(0, 0, Mth.sign(fz));
                    fz -= Mth.sign(fz);
                }
                if (y < alto - 1 && r.nextInt(3) == 0) {
                    double g = r.nextDouble() * 6.28;
                    a.hojas(a.crece(q, g, 0.5, 4 + r.nextInt(3), 2), 2.8);
                }
            }
        }
        int puntas = 4 + r.nextInt(2);
        for (int i = 0; i < puntas; i++) a.hojas(a.crece(q, rumbo + i * 6.28 / puntas + r.nextDouble() * 0.5, 0.6, 5 + r.nextInt(3), 2), 3 + r.nextDouble());
        a.hojas(q.above(2), 3.6);
        // el pie se abre en raíces
        for (int i = 0; i < 6; i++) {
            Direction d = Direction.from2DDataValue(i & 3);
            if (hada && d == frente) continue;
            BlockPos b = p.relative(d, 2).relative(d.getClockWise(), r.nextInt(3) - 1);
            for (int y = r.nextInt(3); y >= -2; y--) a.madera(b.above(y), y > 0 ? Direction.Axis.Y : null);
            if (r.nextBoolean()) for (int y = 0; y >= -2; y--) a.madera(b.relative(d).above(y), d.getAxis());
        }
        BlockPos nicho = p.above().relative(frente);
        if (hada) {
            for (int y = 0; y < 3; y++) for (int l = -1; l <= 1; l++) {
                BlockPos b = nicho.above(y).relative(frente.getClockWise(), l);
                if (l == 0) a.todo.put(b, Blocks.AIR.defaultBlockState());
                else a.madera(b, Direction.Axis.Y);
                // delante, sitio para asomarse
                a.todo.remove(b.relative(frente));
            }
            a.madera(nicho.above(3), null);
        }
        a.copiar(n);
        if (hada && n.ensureCanWrite(nicho)) {
            HadaArraigada h = Beasts.HADA_ARRAIGADA.get().create(n.getLevel());
            if (h != null) {
                h.arraigar(nicho, frente);
                n.addFreshEntity(h);
            }
        }
        return true;
    }

    private static boolean partido(WorldGenLevel n, BlockPos p, RandomSource r) {
        Copa a = new Copa(r);
        int alto = 2 + r.nextInt(4);
        for (int y = 1; y <= alto; y++) a.madera(p.above(y), Direction.Axis.Y);
        // astillas donde se quebró, que en vivo echan hojas nuevas
        a.rama(p.above(alto + 1));
        if (r.nextBoolean()) a.rama(p.above(alto + 2));
        Direction d = Direction.Plane.HORIZONTAL.getRandomDirection(r);
        a.rama(p.above(alto).relative(d));
        a.rama(p.above(alto + 1).relative(d));
        a.hojas(p.above(alto + 1), 1.9);
        a.copiar(n);
        return true;
    }

    private static boolean caido(WorldGenLevel n, BlockPos p, RandomSource r) {
        Copa a = new Copa(r);
        Direction d = Direction.Plane.HORIZONTAL.getRandomDirection(r);
        int largo = 4 + r.nextInt(4), y = p.getY();
        for (int i = 0; i < largo; i++) {
            BlockPos s = firme(n, p.getX() + d.getStepX() * i, p.getZ() + d.getStepZ() * i);
            if (s == null || Math.abs(s.getY() - y) > 1) {
                largo = i;
                break;
            }
            y = Math.max(y, s.getY());
        }
        if (largo < 3) return false;
        for (int i = 0; i < largo; i++) a.madera(new BlockPos(p.getX() + d.getStepX() * i, y + 1, p.getZ() + d.getStepZ() * i), d.getAxis());
        BlockPos fin = new BlockPos(p.getX() + d.getStepX() * (largo - 1), y + 1, p.getZ() + d.getStepZ() * (largo - 1));
        a.rama(fin.relative(d));
        a.rama(fin.relative(d.getClockWise()));
        a.rama(fin.relative(d).above());
        a.hojas(fin.relative(d).above(), 1.8);
        a.copiar(n);
        return true;
    }

    // ---------- las casas ----------

    /** Dónde está cada casa de la aldea de las hadas. */
    public static BlockPos casa(BlockPos c, int i) {
        RandomSource r = RandomSource.create(c.asLong() * 31 + i * 7919L);
        double g = i * Math.PI * 2 / CASAS + r.nextDouble() * 0.5, d = 86 + r.nextInt(74);
        return new BlockPos(c.getX() + (int) (Math.cos(g) * d), c.getY(), c.getZ() + (int) (Math.sin(g) * d));
    }

    private static boolean enCasa(BlockPos c, int x, int z) {
        for (int i = 0; i < CASAS; i++) {
            BlockPos p = casa(c, i);
            if (Math.hypot(p.getX() - x, p.getZ() - z) < 14) return true;
        }
        return false;
    }

    private static void casas(WorldGenLevel n, BlockPos c, int x0, int z0, List<int[]> ocupado) {
        for (int i = 0; i < CASAS; i++) {
            BlockPos p = casa(c, i);
            if (p.getX() >> 4 != x0 >> 4 || p.getZ() >> 4 != z0 >> 4) continue;
            if (arroyo(c, p.getX(), p.getZ()) < 12) continue;
            casa(n, p, Direction.getNearest(p.getX() - c.getX(), 0, p.getZ() - c.getZ()), i, RandomSource.create(c.asLong() + i));
            ocupado.add(new int[]{p.getX(), p.getZ(), 6});
        }
    }

    /** Altura del terreno de verdad en esa columna, sin contar plantas, ramas ni troncos. */
    private static int terreno(WorldGenLevel n, int x, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, n.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), z);
        for (int i = 0; i < 40; i++, p.move(0, -1, 0)) {
            BlockState b = n.getBlockState(p);
            if (b.isSolid() && !Ceniza.esCopa(b) && !b.is(BlockTags.LOGS) && !b.is(BlockTags.LEAVES) || !b.getFluidState().isEmpty()) return p.getY();
        }
        return p.getY();
    }

    /** El hueco de la casa: siete por siete con las esquinas cortadas, siempre el mismo para que los muebles quepan. */
    private static boolean hueco(int x, int z) {
        return x * x + z * z <= 13;
    }

    private static boolean bordea(int x, int z) {
        for (int i = -1; i <= 1; i++) for (int k = -1; k <= 1; k++) if (hueco(x + i, z + k)) return true;
        return false;
    }

    private static BlockState peldano(Direction sube) {
        return Ceniza.ESCALERAS.get().defaultBlockState().setValue(StairBlock.FACING, sube);
    }

    /** Un tronco hueco y roto por arriba, con la puerta hacia el lado más llano. Todo quedó como estaba: la mesa puesta y nadie. */
    private static void casa(WorldGenLevel n, BlockPos sitio, Direction huida, int cual, RandomSource r) {
        // el piso va a la altura más común del terreno; en una ladera imposible no vivía nadie
        List<Integer> alturas = new ArrayList<>();
        for (int x = -6; x <= 6; x += 2) for (int z = -6; z <= 6; z += 2) alturas.add(terreno(n, sitio.getX() + x, sitio.getZ() + z));
        alturas.sort(null);
        if (alturas.get(alturas.size() - 1) - alturas.get(0) > 9) return;
        BlockPos s = new BlockPos(sitio.getX(), alturas.get(alturas.size() / 2), sitio.getZ());
        if (!n.getFluidState(s).isEmpty()) return;
        Direction puerta = huida;
        int mejor = Integer.MAX_VALUE;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int mal = d == huida ? 0 : d == huida.getOpposite() ? 3 : 1;
            for (int k = 6; k <= 11; k++) mal += 2 * Math.abs(terreno(n, s.getX() + d.getStepX() * k, s.getZ() + d.getStepZ() * k) - s.getY());
            if (mal < mejor) {
                mejor = mal;
                puerta = d;
            }
        }
        Direction lado = puerta.getClockWise(), fondo = puerta.getOpposite();
        // el monte se aparta: desde la pared sube como mucho un bloque por paso
        for (int x = -13; x <= 13; x++) for (int z = -13; z <= 13; z++) {
            double d = Math.hypot(x, z);
            if (d > 13) continue;
            int tope = s.getY() + (int) Math.max(0, (d - 7) * 1.1), alto = terreno(n, s.getX() + x, s.getZ() + z);
            if (alto <= tope) continue;
            for (int y = n.getHeight(Heightmap.Types.WORLD_SURFACE, s.getX() + x, s.getZ() + z); y > tope; y--) {
                BlockPos p = new BlockPos(s.getX() + x, y, s.getZ() + z);
                if (!Ceniza.esCopa(n.getBlockState(p))) poner(n, p, Blocks.AIR.defaultBlockState());
            }
            poner(n, new BlockPos(s.getX() + x, tope, s.getZ() + z), Ceniza.HIERBA.get().defaultBlockState());
            for (int y = 1; y < 4; y++) {
                BlockPos p = new BlockPos(s.getX() + x, tope - y, s.getZ() + z);
                if (n.getBlockState(p).isSolid()) poner(n, p, Ceniza.TIERRA.get().defaultBlockState());
            }
        }
        Copa a = new Copa(r);
        for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++) {
            double g = Math.atan2(z, x), d = Math.hypot(x, z), radio = 4.75 + 0.35 * Math.sin(5 * g + cual), pie = radio + 1.3 * Math.max(0, Math.sin(4 * g + cual * 2));
            boolean dentro = hueco(x, z), pared = !dentro && bordea(x, z);
            // el borde roto: alto por un lado y mordido por el otro
            int roto = 10 + (int) Math.round(1.6 * Math.sin(g + cual) + 1.1 * Math.sin(3 * g + cual * 1.7));
            for (int y = 0; y <= roto; y++) {
                BlockPos p = s.offset(x, y, z);
                if (dentro) {
                    if (y == 0 || y == 6 && Math.max(Math.abs(x), Math.abs(z)) > 1) a.todo.put(p, Ceniza.TABLONES.get().defaultBlockState());
                    else a.todo.put(p, Blocks.AIR.defaultBlockState());
                } else if (pared || d <= (y <= 1 ? pie - y * 0.6 : y <= 5 ? radio : 0)) a.madera(p, Direction.Axis.Y);
            }
            // los cimientos bajan hasta tocar suelo
            if (dentro || pared || d <= pie) for (int y = 1; y <= 12; y++) {
                BlockPos p = s.offset(x, -y, z);
                if (n.getBlockState(p).isSolid() && y > 1) break;
                a.madera(p, Direction.Axis.Y);
            }
        }
        double g = r.nextDouble() * 6.28;
        for (int i = 0; i < 5; i++) {
            double h = g + i * 1.26;
            BlockPos q = s.offset((int) Math.round(Math.cos(h) * 4), 7, (int) Math.round(Math.sin(h) * 4));
            for (int k = 0; k < 3 && hueco(q.getX() - s.getX(), q.getZ() - s.getZ()); k++) q = q.offset(Mth.sign(Math.round(Math.cos(h) * 2)), 0, Mth.sign(Math.round(Math.sin(h) * 2)));
            a.hojas(a.crece(q, h, 0.6, 5 + r.nextInt(3), 3), 3.2);
        }
        // el hueco de la puerta, con dos postes y un dintel, y una ventana a cada lado
        for (int k = 4; k <= 7; k++) for (int y = 1; y <= 2; y++) a.todo.put(s.relative(puerta, k).above(y), Blocks.AIR.defaultBlockState());
        for (int l = -1; l <= 1; l++) for (int y = 1; y <= 3; y++) {
            a.todo.put(s.relative(puerta, 6).relative(lado, l).above(y), Blocks.AIR.defaultBlockState());
            a.todo.put(s.relative(puerta, 7).relative(lado, l).above(y), Blocks.AIR.defaultBlockState());
            if (l != 0) a.madera(s.relative(puerta, 5).relative(lado, l).above(y), Direction.Axis.Y);
            else if (y == 3) a.madera(s.relative(puerta, 5).above(y), lado.getAxis());
        }
        boolean enX = lado.getAxis() == Direction.Axis.Z;
        BlockState reja = Ceniza.VALLA.get().defaultBlockState().setValue(enX ? FenceBlock.EAST : FenceBlock.NORTH, true).setValue(enX ? FenceBlock.WEST : FenceBlock.SOUTH, true);
        for (Direction l : new Direction[]{lado, lado.getOpposite()}) for (int k = 4; k <= 7; k++) a.todo.put(s.relative(l, k).above(2), k == 4 ? reja : Blocks.AIR.defaultBlockState());
        for (var e : a.todo.entrySet()) {
            if (!n.ensureCanWrite(e.getKey())) continue;
            BlockState b = e.getValue();
            if (b.is(Ceniza.HOJAS.get()) && !n.getBlockState(e.getKey()).isAir()) continue;
            if (b.is(Ceniza.RAMA.get())) for (Direction d : Direction.values()) {
                BlockState v = a.todo.get(e.getKey().relative(d));
                b = b.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d), v != null && (v.is(Ceniza.RAMA.get()) || v.is(Ceniza.TRONCO.get()) || v.is(Ceniza.LENO.get())));
            }
            n.setBlock(e.getKey(), b, 2);
        }
        // el camino: dos tablas de porche y luego escalones hasta dar con el suelo
        int y = s.getY();
        for (int k = 5; k <= 13; k++) {
            BlockPos eje = s.relative(puerta, k);
            int meta = terreno(n, eje.getX(), eje.getZ()), va = k < 7 ? 0 : Mth.sign(meta - y);
            if (k >= 7 && va == 0) break;
            int ancho = k == 5 ? 0 : 1;
            for (int l = -ancho; l <= ancho; l++) {
                BlockPos p = new BlockPos(eje.getX(), y, eje.getZ()).relative(lado, l);
                for (int h = 1; h <= 3; h++) if (k > 5 || h < 3) poner(n, p.above(h), Blocks.AIR.defaultBlockState());
                poner(n, p, va < 0 ? peldano(fondo) : Ceniza.TABLONES.get().defaultBlockState());
                if (va > 0) {
                    poner(n, p.above(), peldano(puerta));
                    poner(n, p.above(4), Blocks.AIR.defaultBlockState());
                }
                for (int h = 1; h <= 10 && !n.getBlockState(p.below(h)).isSolid(); h++) poner(n, p.below(h), Ceniza.LENO.get().defaultBlockState());
            }
            y += va;
        }
        BlockPos o = s.above();
        // la hoja de la puerta, entreabierta
        for (int k = 0; k < 2; k++) poner(n, o.relative(puerta, 4).above(k), Ceniza.PUERTA.get().defaultBlockState().setValue(DoorBlock.FACING, fondo).setValue(DoorBlock.OPEN, true)
                .setValue(DoorBlock.HALF, k == 0 ? net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER : net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        // la mesa puesta para dos, justo bajo el agujero del techo
        poner(n, o, Ceniza.VALLA.get().defaultBlockState());
        poner(n, o.above(), Ceniza.PLACA.get().defaultBlockState());
        poner(n, o.relative(lado), peldano(lado));
        poner(n, o.relative(lado.getOpposite()), peldano(lado.getOpposite()));
        // contra el fondo: la cama con las sábanas de ceniza, la mesilla con su vela y el cofre
        BlockPos pared = o.relative(fondo, 3);
        poner(n, pared.relative(lado, 1), Blocks.LIGHT_GRAY_BED.defaultBlockState().setValue(BedBlock.FACING, lado).setValue(BedBlock.PART, BedPart.FOOT));
        poner(n, pared.relative(lado, 2), Blocks.LIGHT_GRAY_BED.defaultBlockState().setValue(BedBlock.FACING, lado).setValue(BedBlock.PART, BedPart.HEAD));
        poner(n, pared, Ceniza.TABLONES.get().defaultBlockState());
        poner(n, pared.above(), Blocks.LIGHT_GRAY_CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 1 + r.nextInt(3)));
        BlockPos cofre = pared.relative(lado, -2);
        poner(n, cofre, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, puerta));
        RandomizableContainer.setBlockEntityLootTable(n, r, cofre, BOTIN);
        // en una de cada dos quedó alguien dentro, encogido en el rincón de la puerta
        if (cual % 2 == 0) poner(n, o.relative(puerta, 2).relative(lado, -2), Ceniza.HADA.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, lado).setValue(Ceniza.POSE, 1));
        int tema = r.nextInt(3);
        for (int k = -2; k <= 2; k++) {
            BlockPos w = pared.relative(lado, k).above(k == 0 ? 2 : 1 + r.nextInt(2));
            if (n.isEmptyBlock(w) && n.getBlockState(w.relative(fondo)).isSolid() && r.nextInt(4) > 0)
                poner(n, w, Ceniza.DIBUJO.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, puerta).setValue(Ceniza.TEMA, tema++ % 3));
        }
    }
}
