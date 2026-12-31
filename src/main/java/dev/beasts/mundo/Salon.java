package dev.beasts.mundo;

import dev.beasts.Beasts;
import dev.beasts.entity.BestiaEntity;
import dev.beasts.entity.Escena;
import dev.beasts.entity.OgroEntity;
import dev.beasts.entity.Raiz;
import dev.beasts.entity.ReyHada;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.UUID;

/**
 * El salón del Rey Ogro está vivo: cambia con la pelea y vuelve a su sitio si se reinicia.
 * Etapas: 0 en calma, 1 puerta cerrada, 2 furia del ogro, 3 capullo, 4 florece, 5 se marchita, 6 último rayo, 7 amanece.
 * Solo toca bloques que sigan siendo los del plano, y apunta cada cambio (también en el disco) para poder deshacerlo.
 */
public final class Salon extends SavedData {
    private static final String NOMBRE = "beasts_halls";
    private static final Factory<Salon> FABRICA = new Factory<>(Salon::new, Salon::leer);
    /** Sin avisar a los vecinos: nada se cae ni se conecta por su cuenta. */
    private static final int MUDO = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    public static final int CINE_FURIA = 2, CINE_CAPULLO = 3, CINE_FLORECE = 4, CINE_MARCHITA = 5, CINE_ALBA = 7;
    private static final int PARED = 22, MAX_GRIETAS = 150, MAX_FLORES = 5;
    /** Diferencia de altura con el plano: la casa del jefe es el bloque de aire sobre el centro del suelo. */
    private static final int BASE = Plano.SALON + 1;
    /** Lo que tarda el árbol en volver a florecer. */
    public static final int TRES_DIAS = 72000;

    private record Cambio(BlockState antes, BlockState puesto) {
    }

    private record Tarea(long cuando, long orden, BlockPos donde, BlockState que, boolean forzar) implements Comparable<Tarea> {
        @Override
        public int compareTo(Tarea o) {
            return cuando != o.cuando ? Long.compare(cuando, o.cuando) : Long.compare(orden, o.orden);
        }
    }

    // ---------- la forma del salón, sacada del plano una sola vez ----------

    private static final class Forma {
        /** Todo el hueco que se abre en el techo, haya bloque o no. */
        final Set<BlockPos> boca = new HashSet<>();
        final List<BlockPos> savia = new ArrayList<>(), hojas = new ArrayList<>(), madera = new ArrayList<>(), luces = new ArrayList<>(), suelo = new ArrayList<>(),
                pozo = new ArrayList<>(), techo = new ArrayList<>(), puerta = new ArrayList<>(), faroles = new ArrayList<>(), cadenas = new ArrayList<>(), saviaFuera = new ArrayList<>(), hojasFuera = new ArrayList<>();
        /** El árbol en flor: en qué se convierte cada bloque a la vista, dentro y fuera, y las flores que le salen. */
        final Map<BlockPos, BlockState> florido = new HashMap<>(), flores = new HashMap<>();
        /** Raíces gigantes alrededor del tronco, con las vetas dentro; `brota` dice cuándo sale cada bloque, del tronco a la punta. */
        final Map<BlockPos, BlockState> raices = new HashMap<>();
        final Map<BlockPos, Integer> brota = new HashMap<>();
        final List<BlockPos> vetas = new ArrayList<>();
        double raizMayor;
        final List<Double> rumbosRaiz = new ArrayList<>();
        /** De la primera veta a la cámara que la enseña. */
        Vec3 desdeVeta = new Vec3(8, 2, 0);
        final List<List<BlockPos>> columnas = new ArrayList<>();
        final Vec3[] centros = new Vec3[6];
        final Vec3 trono;

        Forma() {
            Plano plano = Plano.obtener();
            double px = Math.cos(plano.puerta()), pz = Math.sin(plano.puerta());
            trono = new Vec3(-px * 18.5, 0, -pz * 18.5);
            for (int i = 0; i < 6; i++) {
                double g = plano.puerta() + Math.PI / 6 + i * Math.PI / 3;
                centros[i] = new Vec3(Math.round(Math.cos(g) * 17), 0, Math.round(Math.sin(g) * 17));
                columnas.add(new ArrayList<>());
            }
            // el resto del árbol: la savia del tronco y las hojas que se ven desde fuera
            for (int x = -Plano.R; x <= Plano.R; x++) for (int z = -Plano.R; z <= Plano.R; z++) for (int y = -Plano.SALON; y <= Plano.ALTO - BASE; y++) {
                BlockState b = plano.en(x, y + BASE, z);
                if (b == null || Math.hypot(x, z) <= 24.5 && y >= -1 && y <= 19) continue;
                BlockPos p = new BlockPos(x, y, z);
                if (b.is(Bosque.SAVIA.get())) saviaFuera.add(p);
                else if (y > -30 && (b.is(Bosque.HOJAS.get()) || b.is(Bosque.HOJAS_FLOR.get())) && alAire(plano, x, y + BASE, z)) hojasFuera.add(p);
            }
            Set<BlockPos> cofres = new HashSet<>(), borde = new HashSet<>();
            for (Plano.Cofre c : plano.cofres) cofres.add(new BlockPos(c.x(), c.y() - BASE, c.z()));
            for (int x = -25; x <= 25; x++) for (int z = -25; z <= 25; z++) {
                double d = Math.hypot(x, z);
                if (d > 24.5) continue;
                double delante = x * px + z * pz, lado = Math.abs(-x * pz + z * px);
                for (int y = -1; y <= Plano.ALTO - BASE; y++) {
                    BlockState b = plano.en(x, y + BASE, z);
                    if (b == null) continue;
                    BlockPos p = new BlockPos(x, y, z);
                    if (y > 9 && d < 7.3) boca.add(p);
                    if (y > 9 && d < 7.3 && !b.isAir() && !b.is(Blocks.LIGHT)) techo.add(p);
                    if (y > 19) continue;
                    if (b.is(Bosque.SAVIA.get())) savia.add(p);
                    else if (b.is(Bosque.HOJAS.get()) || b.is(Bosque.HOJAS_FLOR.get())) hojas.add(p);
                    else if (b.is(Bosque.LENO.get()) && y >= 0) madera.add(p);
                    else if (b.is(Blocks.LIGHT)) luces.add(p);
                    else if (b.is(Blocks.SOUL_LANTERN)) faroles.add(p);
                    else if (b.is(Blocks.CHAIN)) cadenas.add(p);
                    if (y >= 0 && y <= 15 && !b.isAir() && !b.is(Blocks.LIGHT)) for (int i = 0; i < 6; i++) if (Math.hypot(x - centros[i].x, z - centros[i].z) <= 2) columnas.get(i).add(p);
                    if (y >= 0 && y <= 7 && b.isAir() && d > PARED + 0.4 && delante > 0 && lado < 2.6) puerta.add(p);
                    if (y == -1 && d < PARED && libre(plano.en(x, BASE, z)) && !cofres.contains(p.above())) {
                        suelo.add(p);
                        if (d >= 19.2) borde.add(p);
                    }
                }
            }
            // quitar uno puede dejar al descubierto a su vecino: se repite hasta que no quede ninguno
            while (borde.removeIf(p -> !cerrado(plano, borde, p))) ;
            pozo.addAll(borde);
            florecer(plano);
            enraizar(plano);
        }

        /** Alrededor hay pared, suelo firme u otro trozo que también se hunde. */
        private static boolean cerrado(Plano plano, Set<BlockPos> borde, BlockPos p) {
            for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                BlockPos v = p.relative(d);
                BlockState b = plano.en(v.getX(), v.getY() + BASE, v.getZ());
                if (!borde.contains(v) && (b == null || !b.canOcclude() || !b.isSolid())) return false;
            }
            return true;
        }

        private static boolean alAire(Plano plano, int x, int y, int z) {
            for (var d : net.minecraft.core.Direction.values()) {
                BlockState b = plano.en(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ());
                if (b == null || b.isAir() || b.is(Blocks.LIGHT)) return true;
            }
            return false;
        }

        private static boolean asoma(Plano plano, int x, int y, int z) {
            for (var d : net.minecraft.core.Direction.values()) {
                BlockState b = plano.en(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ());
                if (b == null || !b.canOcclude()) return true;
            }
            return false;
        }

        static boolean dentro(BlockPos p) {
            return Math.hypot(p.getX(), p.getZ()) <= 24.5 && p.getY() >= -1 && p.getY() <= 19;
        }

        private static boolean esHoja(BlockState b) {
            return b.is(Bosque.HOJAS.get()) || b.is(Bosque.HOJAS_FLOR.get());
        }

        private void florecer(Plano plano) {
            RandomSource r = RandomSource.create(1746);
            for (int x = -Plano.R; x <= Plano.R; x++) for (int z = -Plano.R; z <= Plano.R; z++) for (int y = -BASE; y <= Plano.ALTO - BASE; y++) {
                BlockState b = plano.en(x, y + BASE, z);
                if (b == null || b.isAir()) continue;
                // el hueco del techo deja a la vista hojas que antes no se veían
                boolean garganta = y > 9 && Math.hypot(x, z) < 13;
                if (!(esHoja(b) ? garganta || alAire(plano, x, y + BASE, z) : asoma(plano, x, y + BASE, z))) continue;
                BlockState n = enFlor(b, x, y, z, r);
                if (n != null) florido.put(new BlockPos(x, y, z), n);
            }
            // flores gigantes sobre la copa, bien separadas
            List<BlockPos> cima = new ArrayList<>(), copa = new ArrayList<>();
            for (BlockPos p : hojasFuera) {
                if (p.getY() > -8) copa.add(p);
                if (p.getY() > 4 && Math.hypot(p.getX(), p.getZ()) > 13 && hueco(plano, p.above()) && hueco(plano, p.above(3))) cima.add(p);
            }
            List<BlockPos> puestas = new ArrayList<>();
            for (int i = 0; i < 900 && puestas.size() < 18 && !cima.isEmpty(); i++) {
                BlockPos p = cima.get(r.nextInt(cima.size()));
                if (puestas.stream().anyMatch(o -> o.distSqr(p) < 110)) continue;
                puestas.add(p);
                double giro = r.nextDouble() * 6, talla = 0.85 + r.nextDouble() * 0.45;
                for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) {
                    double d = Math.hypot(x, z) / talla;
                    if (d > 2 + 2.9 * Math.abs(Math.cos(2.5 * Math.atan2(z, x) + giro))) continue;
                    // cinco pétalos que se levantan hacia la punta, y el corazón dorado
                    int alto = 1 + (d > 2.4 ? 1 : 0) + (d > 3.9 ? 1 : 0);
                    flor(plano, p.offset(x, alto, z), d < 1.3 ? Bosque.CORAZON_FLOR.get().defaultBlockState() : Bosque.PETALO_GIGANTE.get().defaultBlockState().setValue(Bosque.TONO, d < 2.5 ? 0 : d < 3.9 ? 1 : 2));
                    if (d < 0.8) {
                        flor(plano, p.offset(x, 2, z), Bosque.CORAZON_FLOR.get().defaultBlockState());
                        flor(plano, p.offset(x, 3, z), Bosque.ESTAMBRES.get().defaultBlockState());
                    } else if (d < 1.3) flor(plano, p.offset(x, 2, z), Bosque.ESTAMBRES.get().defaultBlockState());
                }
            }
            // y racimos rosas por toda la copa
            for (int i = 0; i < 70 && !copa.isEmpty(); i++) {
                BlockPos p = copa.get(r.nextInt(copa.size()));
                if (Math.hypot(p.getX(), p.getZ()) < 11) continue;
                double t = 1.5 + r.nextDouble() * 1.3;
                for (BlockPos q : BlockPos.betweenClosed(p.offset(-3, -3, -3), p.offset(3, 3, 3))) if (q.distSqr(p) <= t * t) flor(plano, q.immutable(), Arena.hoja(Bosque.RACIMO.get()));
            }
            // pétalos caídos sobre el musgo de la aldea
            for (BlockPos p : florido.keySet()) {
                BlockPos a = p.above();
                if (p.getY() < -20 && florido.get(p).is(Blocks.MOSS_BLOCK) && hueco(plano, a) && r.nextInt(3) > 0) flores.put(a, Blocks.PINK_PETALS.defaultBlockState().setValue(net.minecraft.world.level.block.PinkPetalsBlock.AMOUNT, 1 + r.nextInt(4)));
            }
            // ni uno dentro del cobertizo del afilador
            flores.keySet().removeIf(p -> Fragua.dentro(p.above(BASE)));
        }

        /** Lo que tardan las raíces en llegar del tronco a la punta, y cuántas vetas esconden entre todas. */
        static final int CRECE = 112, VETAS = 8;

        /** El centro de la raíz a la altura s (0 en el tronco, 1 en la punta): serpentea y asoma en arcos. `rama` la desvía a un lado. */
        private static Vec3 cauce(double g, double s, double rama) {
            double d = 11 + 45 * s, a = g + 0.16 * Math.sin(s * 7 + g * 3) * (0.4 + s) + rama * Math.max(0, s - 0.36);
            return new Vec3(Math.cos(a) * d, -BASE + 0.8 + 9 * Math.abs(Math.cos(s * Math.PI * (rama == 0 ? 2.2 : 2.7))) * (1 - 0.62 * s), Math.sin(a) * d);
        }

        private void enraizar(Plano plano) {
            RandomSource r = RandomSource.create(99);
            // se buscan los rumbos con más sitio, para no atravesar chozas ni la rampa
            List<double[]> rumbos = new ArrayList<>();
            for (int i = 0; i < 90; i++) {
                double g = i * Math.PI / 45;
                int choca = 0;
                for (double s = 0.1; s <= 0.8; s += 0.015) for (int k = -1; k <= 1; k++) if (!hueco(plano, BlockPos.containing(cauce(g, s, 0).add(-Math.sin(g) * k * 2.5, 1, Math.cos(g) * k * 2.5)))) choca++;
                rumbos.add(new double[]{g, choca});
            }
            rumbos.sort(java.util.Comparator.comparingDouble(a -> a[1]));
            List<Double> puestos = new ArrayList<>();
            for (double[] c : rumbos) {
                if (puestos.size() == 8) break;
                if (puestos.stream().allMatch(o -> Math.abs(Math.IEEEremainder(o - c[0], Math.PI * 2)) > 0.6)) puestos.add(c[0]);
            }
            raizMayor = puestos.get(0);
            rumbosRaiz.addAll(puestos);
            for (int i = 0; i < puestos.size(); i++) {
                double g = puestos.get(i);
                for (double rama : new double[]{0, 0.75, -0.75}) for (double s = rama == 0 ? 0 : 0.34; s <= (rama == 0 ? 1 : 0.88); s += 0.008) {
                    Vec3 c = cauce(g, s, rama);
                    if (Math.hypot(c.x, c.z) > Raices.DESDE) break;
                    double radio = (4.6 - 2.1 * s) * (rama == 0 ? 1 : 0.68);
                    for (BlockPos q : BlockPos.betweenClosed(BlockPos.containing(c.add(-5, -5, -5)), BlockPos.containing(c.add(5, 5, 5)))) {
                        if (q.getY() < -BASE + 1 || Vec3.atCenterOf(q).distanceTo(c) > radio || raices.containsKey(q) || !hueco(plano, q)) continue;
                        BlockPos p = q.immutable();
                        int cuando = (int) (s * CRECE) + i % 4 * 3;
                        raices.put(p, (r.nextInt(11) == 0 ? Blocks.MOSS_BLOCK : Bosque.RAIZ.get()).defaultBlockState());
                        brota.put(p, cuando);
                        // la hierba tapada se volvería tierra: la raíz también ocupa su sitio, y luego se le devuelve
                        BlockState abajo = plano.en(p.getX(), p.getY() - 1 + BASE, p.getZ());
                        if (p.getY() == -BASE + 1 && abajo != null && abajo.is(Blocks.GRASS_BLOCK)) {
                            raices.put(p.below(), Bosque.RAIZ.get().defaultBlockState());
                            brota.put(p.below(), cuando);
                        }
                    }
                }
            }
            // la savia corre por el lomo
            for (double g : puestos) for (double rama : new double[]{0, 0.75, -0.75}) for (double s = rama == 0 ? 0.1 : 0.36; s <= 0.72; s += 0.01) {
                Vec3 c = cauce(g, s, rama);
                BlockPos p = BlockPos.containing(c.x, c.y + 7, c.z);
                for (int i = 0; i < 14 && !raices.containsKey(p); i++) p = p.below();
                if (raices.containsKey(p)) raices.put(p, Raices.savia());
            }
            // el metal es raro: una veta suelta de vez en cuando, a la vista y lejos de las demás
            List<BlockPos> piel = new ArrayList<>();
            for (BlockPos p : raices.keySet()) if (p.getY() > -BASE + 2 && p.getY() < -BASE + 7 && Math.hypot(p.getX(), p.getZ()) > 17 && Math.hypot(p.getX(), p.getZ()) < 41 && asomada(p)) piel.add(p);
            piel.sort(java.util.Comparator.comparingLong(BlockPos::asLong));
            for (int i = 0; i < 4000 && vetas.size() < VETAS && !piel.isEmpty(); i++) {
                BlockPos p = piel.get(r.nextInt(piel.size()));
                if (r.nextDouble() > Raices.suerte(Math.hypot(p.getX(), p.getZ())) || vetas.stream().anyMatch(o -> o.distSqr(p) < 180)) continue;
                Vec3 v = vista(plano, p);
                if (v == null) continue;
                if (vetas.isEmpty()) desdeVeta = v;
                vetas.add(p);
            }
            for (BlockPos p : vetas) raices.put(p, Bosque.MINERAL.get().defaultBlockState().setValue(Bosque.Mineral.VIVO, false));
        }

        /** Desde dónde se ve bien ese bloque, sin nada en medio; nulo si no hay forma. */
        @javax.annotation.Nullable
        private Vec3 vista(Plano plano, BlockPos p) {
            for (int k = 0; k < 24; k++) {
                double g = Math.atan2(p.getZ(), p.getX()) + (k % 2 == 0 ? 1 : -1) * (k / 2) * Math.PI / 12;
                Vec3 v = new Vec3(Math.cos(g) * 8, 2.4, Math.sin(g) * 8);
                boolean libre = true;
                for (double t = 0.16; t <= 1.1 && libre; t += 0.05) for (int l = -1; l <= 1 && libre; l++) {
                    BlockPos q = BlockPos.containing(Vec3.atCenterOf(p).add(v.scale(t)).add(-Math.sin(g) * l * t * 1.6, 0, Math.cos(g) * l * t * 1.6));
                    libre = !raices.containsKey(q) && hueco(plano, q);
                }
                if (libre) return v;
            }
            return null;
        }

        private boolean asomada(BlockPos p) {
            for (var d : net.minecraft.core.Direction.values()) if (d != net.minecraft.core.Direction.DOWN && !raices.containsKey(p.relative(d))) return true;
            return false;
        }

        private static boolean hueco(Plano plano, BlockPos p) {
            BlockState b = plano.en(p.getX(), p.getY() + BASE, p.getZ());
            return b == null || b.isAir();
        }

        private void flor(Plano plano, BlockPos p, BlockState b) {
            if (!dentro(p) && hueco(plano, p)) flores.put(p, b);
        }

        /** El mismo bloque, en verde, marrón y rosa. El rosa va a manchas, como en un cerezo. */
        @javax.annotation.Nullable
        private static BlockState enFlor(BlockState b, int x, int y, int z, RandomSource r) {
            double mancha = Math.sin(x * 0.33 + y * 0.21) + Math.sin(z * 0.37 - y * 0.27) + Math.sin((x + z) * 0.19) + r.nextDouble() * 1.4 - 0.7;
            if (esHoja(b)) return Arena.hoja(mancha > 0.75 ? Bosque.RACIMO.get() : r.nextInt(5) == 0 ? Bosque.HOJAS_BROTE.get() : Blocks.OAK_LEAVES);
            if (b.is(Bosque.LIANA.get())) return Blocks.CAVE_VINES_PLANT.defaultBlockState();
            if (b.is(Bosque.MUSGO.get())) return Blocks.MOSS_BLOCK.defaultBlockState();
            if (b.is(Bosque.SAVIA.get())) return Bosque.SAVIA_FLORIDA.get().defaultBlockState();
            if (b.is(Bosque.RUNICO.get())) return Blocks.STRIPPED_OAK_WOOD.defaultBlockState();
            if (b.is(Bosque.LENO.get())) return mancha > 1.6 ? Blocks.MOSS_BLOCK.defaultBlockState() : Blocks.OAK_WOOD.withPropertiesOf(b);
            Block n = b.is(Bosque.LENO_PELADO.get()) ? Blocks.STRIPPED_OAK_WOOD : b.is(Bosque.TRONCO.get()) ? Blocks.OAK_LOG : b.is(Bosque.TRONCO_PELADO.get()) ? Blocks.STRIPPED_OAK_LOG
                    : b.is(Bosque.TABLONES.get()) ? Blocks.OAK_PLANKS : b.is(Bosque.LOSA.get()) ? Blocks.OAK_SLAB : b.is(Bosque.VALLA.get()) ? Blocks.OAK_FENCE : null;
            return n == null ? null : n.withPropertiesOf(b);
        }

        private static boolean libre(BlockState b) {
            return b != null && (b.isAir() || b.is(Blocks.LIGHT));
        }
    }

    private static Forma forma;

    private static synchronized Forma forma() {
        if (forma == null) forma = new Forma();
        return forma;
    }

    /** Por dónde cruzan las raíces del tronco esa distancia: x, z y si es madre (1) o rama (0). */
    static List<double[]> puntas(double d) {
        List<double[]> l = new ArrayList<>();
        for (double g : forma().rumbosRaiz) for (double rama : new double[]{0, 0.75, -0.75}) {
            Vec3 c = Forma.cauce(g, (d - 11) / 45, rama);
            l.add(new double[]{c.x, c.z, rama == 0 ? 1 : 0});
        }
        return l;
    }

    /** La veta que enseña la cinemática, contando desde el centro del salón, y desde dónde se la mira. */
    public static Vec3[] veta() {
        Forma f = forma();
        return new Vec3[]{f.vetas.isEmpty() ? Vec3.ZERO : Vec3.atLowerCornerOf(f.vetas.get(0)).add(0, 0.5, 0), f.desdeVeta};
    }

    // ---------- registro ----------

    private final Map<BlockPos, Arena> arenas = new HashMap<>();

    public static Salon de(ServerLevel n) {
        return n.getDataStorage().computeIfAbsent(FABRICA, NOMBRE);
    }

    public static void tick(net.neoforged.neoforge.event.tick.LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel n)) return;
        Salon s = de(n);
        if (!s.deudas.isEmpty()) s.saldar(n);
        if (s.arenas.isEmpty()) return;
        for (Arena a : new ArrayList<>(s.arenas.values())) {
            if (n.isPositionEntityTicking(a.casa)) a.tick(n, s);
            a.extender(n, s);
        }
    }

    /** Un cambio en un trozo de mapa que no está cargado: se hace en cuanto alguien vuelva por allí. */
    private record Deuda(BlockPos donde, BlockState espera, BlockState que) {
    }

    private final Map<Long, List<Deuda>> deudas = new HashMap<>();

    /** Cambia el bloque si sigue siendo el esperado; si está lejos y sin cargar, lo deja apuntado. */
    private void cambiar(ServerLevel n, BlockPos p, BlockState espera, BlockState que) {
        long t = net.minecraft.world.level.ChunkPos.asLong(p);
        // si ya se le debe algo a ese trozo, va detrás
        if (deudas.containsKey(t) || !n.isLoaded(p)) deudas.computeIfAbsent(t, k -> new ArrayList<>()).add(new Deuda(p, espera, que));
        else if (Arena.sigue(n.getBlockState(p), espera)) n.setBlock(p, que, MUDO);
    }

    private void saldar(ServerLevel n) {
        int trozos = 0;
        for (var i = deudas.entrySet().iterator(); i.hasNext() && trozos < 8; ) {
            var e = i.next();
            if (n.getChunkSource().getChunkNow(net.minecraft.world.level.ChunkPos.getX(e.getKey()), net.minecraft.world.level.ChunkPos.getZ(e.getKey())) == null) continue;
            for (Deuda d : e.getValue()) if (Arena.sigue(n.getBlockState(d.donde), d.espera)) n.setBlock(d.donde, d.que, MUDO);
            i.remove();
            trozos++;
            setDirty();
        }
    }

    /** Lo llama el jefe en cada tick: así el salón sabe quién pelea y cómo va. */
    public static void vive(BestiaEntity jefe) {
        if (!(jefe.level() instanceof ServerLevel n)) return;
        Salon s = de(n);
        Arena a = s.arenas.get(jefe.casa());
        if (a == null) {
            if (jefe.tickCount % 20 != 1 || !encaja(n, jefe.casa())) return;
            s.arenas.put(jefe.casa(), a = new Arena(jefe.casa()));
            a.fresca = true;
        }
        a.jefe = jefe;
    }

    @javax.annotation.Nullable
    private static Arena arena(BestiaEntity jefe) {
        return jefe.level() instanceof ServerLevel n ? de(n).arenas.get(jefe.casa()) : null;
    }

    /** Si alrededor de ese punto está de verdad el salón del plano. */
    private static boolean encaja(ServerLevel n, BlockPos casa) {
        int bien = 0, todos = 0;
        for (BlockPos p : forma().savia) {
            if (p.getY() != -1) continue;
            todos++;
            if (n.getBlockState(casa.offset(p)).is(Bosque.SAVIA.get())) bien++;
        }
        return bien > todos * 0.7;
    }

    /** Deja el salón como al principio, ya. */
    public static void reiniciar(ServerLevel n, BlockPos casa) {
        Salon s = de(n);
        Arena a = s.arenas.remove(casa);
        if (a != null) a.deshacer(n);
        Camara.cierra(n, casa);
        s.setDirty();
    }

    /** Cuánto le queda al árbol para volver a estar en flor: de 0 (recién seco) a 1. */
    public static double brotado(ServerLevel n, BlockPos casa) {
        Arena a = de(n).arenas.get(casa);
        return a == null ? 0 : a.van < 0 ? 1 : a.brotado(n);
    }

    /** Para las comprobaciones: etapa y cuántos bloques hay cambiados. */
    public static int[] estado(ServerLevel n, BlockPos casa) {
        Arena a = de(n).arenas.get(casa);
        return a == null ? new int[]{0, 0, 0} : new int[]{a.etapa, a.cambios.size(), a.cola.size()};
    }

    public static void sonar(Level n, Vec3 p, String que, float volumen, float tono) {
        n.playSound(null, p.x, p.y, p.z, BuiltInRegistries.SOUND_EVENT.get(Beasts.id("hall." + que)), SoundSource.HOSTILE, volumen * 1.4F, tono);
    }

    // ---------- cinemáticas ----------

    /** Quién está mirando una y hasta cuándo: mientras tanto nada le hace daño. */
    private static final Map<UUID, Long> MIRAN = new HashMap<>();

    public static boolean mirando(ServerPlayer j) {
        Long hasta = MIRAN.get(j.getUUID());
        if (hasta == null) return false;
        long falta = hasta - j.level().getGameTime();
        return falta > 0 && falta < 560;
    }

    /** Cuando todos la han saltado, la pelea sigue. */
    public static void saltar(ServerPlayer j, BlockPos casa) {
        Arena a = de(j.serverLevel()).arenas.get(casa);
        if (a == null || !a.publico.remove(j.getUUID()) || !a.publico.isEmpty()) return;
        long ahora = j.level().getGameTime();
        a.cineHasta = ahora;
        if (a.jefe != null) a.jefe.congelar(12, null);
        for (ServerPlayer p : j.serverLevel().players()) MIRAN.computeIfPresent(p.getUUID(), (k, v) -> Math.min(v, ahora + 20));
    }

    // ---------- lo que piden los jefes ----------

    /** El suelo se raja en estrella alrededor del golpe. */
    public static void agrietar(BestiaEntity jefe, Vec3 en, double radio) {
        Arena a = arena(jefe);
        if (a != null && a.etapa == 2) a.agrietar((ServerLevel) jefe.level(), en, radio);
    }

    /** Si acaba de estrellarse contra una columna la astilla, sin llegar a romperla. */
    public static boolean chocaColumna(BestiaEntity jefe) {
        Arena a = arena(jefe);
        if (a == null) return false;
        ServerLevel n = (ServerLevel) jefe.level();
        Vec3 p = jefe.position().subtract(a.centro());
        for (int i = 0; i < 6; i++) {
            if (p.subtract(forma().centros[i]).horizontalDistance() > 4.4) continue;
            for (BlockPos b : forma().columnas.get(i)) if (b.getY() < 6 && n.random.nextInt(5) < 2) a.poner(n, b, Bosque.AGRIETADO.get().defaultBlockState(), false);
            Vec3 c = a.centro().add(forma().centros[i]).add(0, 3, 0);
            n.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Bosque.LENO.get().defaultBlockState()), c.x, c.y, c.z, 160, 1.6, 1.8, 1.6, 0.2);
            sonar(n, c, "creak", 2.4F, 0.8F);
            return true;
        }
        return false;
    }

    /** El último rayo muerde la columna que toca; aguanta en pie hasta que se apaga. */
    public static void muerde(BestiaEntity jefe, Vec3 donde) {
        Arena a = arena(jefe);
        if (a == null) return;
        Vec3 p = donde.subtract(a.centro());
        for (int i = 0; i < 6; i++) if (p.subtract(forma().centros[i]).horizontalDistance() < 3) {
            a.partidas.add(i);
            for (BlockPos b : forma().columnas.get(i)) if (Vec3.atCenterOf(b).distanceTo(p.add(0.5, 0, 0.5)) < 1.9) a.poner((ServerLevel) jefe.level(), b, Bosque.AGRIETADO.get().defaultBlockState(), false);
        }
    }

    /** Apagado el rayo, las columnas que mordió se parten por la mitad. */
    public static void parte(BestiaEntity jefe) {
        Arena a = arena(jefe);
        if (a == null) return;
        ServerLevel n = (ServerLevel) jefe.level();
        for (int i : a.partidas) {
            for (BlockPos b : forma().columnas.get(i)) {
                double corte = 3.4 + 1.3 * Math.sin(b.getX() * 1.7 + b.getZ() * 2.3), arriba = 9.5 + 1.4 * Math.sin(b.getX() * 2.1 - b.getZ() * 1.3);
                if (b.getY() > corte && b.getY() < arriba) a.luego(n, b, Blocks.AIR.defaultBlockState(), 4 + (int) (arriba - b.getY()) * 2);
            }
            Vec3 c = a.centro().add(forma().centros[i]).add(0, 6, 0);
            n.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Bosque.MARCHITO.get().defaultBlockState()), c.x, c.y, c.z, 260, 1.2, 2.2, 1.2, 0.25);
            sonar(n, c, "creak", 3, 0.7F);
            sonar(n, c, "branch", 2.4F, 0.7F);
        }
        a.partidas.clear();
    }

    // ---------- una pelea ----------

    private static final class Arena {
        final BlockPos casa;
        final Map<BlockPos, Cambio> cambios = new HashMap<>();
        final PriorityQueue<Tarea> cola = new PriorityQueue<>();
        final Set<Integer> partidas = new HashSet<>();
        final Map<UUID, Integer> encima = new HashMap<>();
        int etapa;
        BestiaEntity jefe;
        /** Recién creada: si no, viene del disco y hay que ponerla en orden antes de seguir. */
        boolean fresca;
        private long orden;
        private int solo, baja, reloj, sinNadie, llaman, entreabierta;
        private boolean cerrar, cerrada;
        private Escena corazon;
        private BlockPos isla;
        private int islaDesde;
        private boolean alba;
        private long cineHasta;
        private boolean deprisa;
        final Set<UUID> publico = new HashSet<>();

        Arena(BlockPos casa) {
            this.casa = casa;
        }

        Vec3 centro() {
            return casa.getBottomCenter();
        }

        /** Lleva la cámara fuera de la pelea; el jefe espera con ese gesto. Sin gesto sigue a lo suyo. */
        private void cine(ServerLevel n, int cual, int dura, @javax.annotation.Nullable String gesto) {
            if (deprisa) return;
            long ahora = n.getGameTime();
            publico.clear();
            for (ServerPlayer p : n.players()) {
                if (!p.isAlive() || p.isSpectator() || p.position().distanceTo(centro()) > 60) continue;
                publico.add(p.getUUID());
                MIRAN.put(p.getUUID(), ahora + dura + 20);
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new dev.beasts.red.Red.Cine(casa, cual, dura, jefe == null ? -1 : jefe.getId()));
            }
            if (publico.isEmpty()) return;
            cineHasta = ahora + dura;
            if (jefe == null) return;
            n.getEntitiesOfClass(dev.beasts.entity.Proyectil.class, new AABB(casa).inflate(40)).forEach(net.minecraft.world.entity.Entity::discard);
            if (jefe instanceof OgroEntity o && o.transformando() > 0) return;
            jefe.congelar(dura + 8, gesto);
        }

        // ---------- bloques ----------

        /** Cambia un bloque del salón. Si no es el del plano (lo puso o lo quitó alguien), no lo toca. */
        boolean poner(ServerLevel n, BlockPos rel, BlockState que, boolean forzar) {
            BlockPos p = casa.offset(rel);
            if (!n.isLoaded(p)) return false;
            BlockState hay = n.getBlockState(p);
            if (hay == que) return false;
            Cambio c = cambios.get(p);
            if (c == null && Math.hypot(rel.getX(), rel.getZ()) > Raices.DESDE - 3 && forzar) {
                // raíz por el monte: el plano no llega, y lo que haya podido construir alguien no se toca
                if (!Raices.cabe(hay) && !hay.is(Blocks.GRASS_BLOCK) && !hay.is(Ceniza.HIERBA.get())) return false;
                cambios.put(p, new Cambio(hay, que));
            } else if (c == null) {
                BlockState plano = Plano.obtener().en(rel.getX(), rel.getY() + BASE, rel.getZ());
                // donde el plano no dice nada solo se rellena aire (el fondo del borde hundido)
                if (plano == null ? !hay.isAir() : !(Ceniza.hace(hay, plano.getBlock()) || hay.isAir() && plano.isAir() || Raices.cabe(hay) && Raices.cabe(plano))) return false;
                cambios.put(p, new Cambio(hay, que));
            } else {
                // la hierba tapada se vuelve tierra sola: sigue siendo cosa nuestra
                if (!sigue(hay, c.puesto) && !forzar) return false;
                if (c.antes == que) cambios.remove(p);
                else cambios.put(p, new Cambio(c.antes, que));
            }
            n.setBlock(p, que, MUDO);
            return true;
        }

        private static boolean sigue(BlockState hay, BlockState puesto) {
            return hay == puesto || puesto.is(Bosque.MINERAL.get()) && hay.is(Bosque.MINERAL.get()) || puesto.is(Blocks.GRASS_BLOCK) && (hay.is(Blocks.DIRT) || hay.is(Blocks.GRASS_BLOCK))
                    || puesto.is(Blocks.CAVE_VINES_PLANT) && (hay.is(Blocks.CAVE_VINES_PLANT) || hay.is(Blocks.CAVE_VINES));
        }

        void luego(ServerLevel n, BlockPos rel, BlockState que, int espera) {
            cola.add(new Tarea(n.getGameTime() + espera, orden++, rel, que, false));
        }

        /** Vuelve a lo que había antes de la pelea. */
        void volver(ServerLevel n, BlockPos rel, int espera) {
            luego(n, rel, null, espera);
        }

        void deshacer(ServerLevel n) {
            cola.clear();
            Salon s = de(n);
            for (var e : cambios.entrySet()) s.cambiar(n, e.getKey(), e.getValue().puesto, e.getValue().antes);
            cambios.clear();
            crecidos.clear();
            faltan = null;
            Renacer.cambiar(n, casa, false);
            limpiar(n, true);
            liberar(n);
            etapa = 0;
            solo = baja = reloj = sinNadie = llaman = entreabierta = 0;
            cerrar = cerrada = alba = false;
            isla = null;
            cineHasta = 0;
            partidas.clear();
            encima.clear();
        }

        /** Nadie se queda dentro de un bloque que vuelve a su sitio. */
        private void liberar(ServerLevel n) {
            for (LivingEntity e : n.getEntitiesOfClass(LivingEntity.class, new AABB(casa).inflate(25, 6, 25))) {
                if (!(e instanceof BestiaEntity) && e.getY() < casa.getY() && e.getY() > casa.getY() - 3 && !n.noCollision(e)) e.teleportTo(e.getX(), casa.getY() + 0.05, e.getZ());
            }
        }

        private void limpiar(ServerLevel n) {
            limpiar(n, false);
        }

        /** El capullo del hada pasa de una etapa a otra: solo se quita al reiniciar. */
        private void limpiar(ServerLevel n, boolean todo) {
            n.getEntitiesOfClass(Escena.class, new AABB(casa).inflate(28, 24, 28), e -> todo || e.tipo() != Escena.Tipo.BROTE).forEach(net.minecraft.world.entity.Entity::discard);
            corazon = null;
        }

        // ---------- ritmo ----------

        private List<ServerPlayer> dentro(ServerLevel n) {
            List<ServerPlayer> l = new ArrayList<>();
            for (ServerPlayer p : n.players()) {
                Vec3 d = p.position().subtract(centro());
                if (p.isAlive() && !p.isSpectator() && !p.isCreative() && d.horizontalDistance() < PARED + 0.4 && Math.abs(d.y) < 20) l.add(p);
            }
            return l;
        }

        private int toca() {
            if (jefe instanceof ReyHada h) return h.isDeadOrDying() ? 7 : h.agonia() ? 6 : h.furia() ? 5 : 4;
            if (jefe instanceof OgroEntity o) return o.sentado() || etapa == 0 && o.getTarget() == null ? 0 : o.transformando() > 0 ? 3 : o.furia() ? 2 : 1;
            return etapa;
        }

        void tick(ServerLevel n, Salon s) {
            if (jefe != null && jefe.isRemoved()) jefe = null;
            if (!fresca) {
                // viene de una partida guardada a medias: se deja como estaba y el jefe, si sigue, lo vuelve a despertar
                if (etapa == 7) {
                    // si ya se había secado del todo, lo que haya vuelto a brotar se queda
                    if (muerto == null) {
                        pintarAlba(n);
                        reloj = 300;
                    } else reloj = 1000;
                    Renacer.ganar(n, casa);
                } else deshacer(n);
                fresca = true;
                s.setDirty();
            }
            hacer(n, s);
            if (jefe == null) {
                if (etapa == 7) {
                    amanecer(n);
                    return;
                }
                if (++solo < 60) return;
                deshacer(n);
                s.arenas.remove(casa);
                s.setDirty();
                return;
            }
            solo = 0;
            int meta = toca();
            if (meta < etapa) {
                if (++baja < 40) return;
                deshacer(n);
                s.setDirty();
                return;
            }
            baja = 0;
            while (etapa < meta) {
                etapa++;
                reloj = 0;
                deprisa = etapa < meta;
                entrar(n, etapa);
                // si se salta etapas (partida retomada, o un golpe enorme), las de en medio se aplican de una vez
                if (deprisa) while (!cola.isEmpty()) aplicar(n, cola.poll());
                deprisa = false;
                s.setDirty();
            }
            boolean cine = n.getGameTime() < cineHasta;
            reloj++;
            List<ServerPlayer> gente = dentro(n);
            puerta(n, gente);
            if (etapa == 2) enGrietas(n, gente);
            if (etapa == 2 || etapa == 4 || etapa == 5) corazon(n);
            if (etapa == 3) capullo(n);
            if (!cine && (etapa == 4 || etapa == 5)) {
                flores(n, gente);
                isla(n);
            }
            if (etapa == 4) {
                // con las raíces sale el color: el bosque entero vuelve a la vida detrás de ellas
                if (reloj == BROTAN + 55) Renacer.cambiar(n, casa, true);
                luna(n);
                bailan(n);
                if (reloj >= BROTAN && reloj <= ABRE_VETA) brotan(n);
            }
            if (etapa == 5) {
                if (reloj < 34) anillo(n, reloj * 0.75, ParticleTypes.FLAME);
                if (reloj >= 110 && reloj < 156) hundir(n);
                if (!cine) {
                    ramas(n, gente);
                    enPozo(n, gente);
                }
                if (reloj % 4 == 0) chispa(n, new BlockParticleOption(ParticleTypes.FALLING_DUST, Bosque.MARCHITAS.get().defaultBlockState()), azarEn(n, 20, 9 + n.random.nextInt(4)));
            }
            if (etapa == 7) amanecer(n);
        }

        /** Trozos de mapa donde las raíces ya han salido, y los que faltan, de cerca a lejos. */
        final Set<Long> crecidos = new HashSet<>();
        private List<Long> faltan;

        /** Las raíces siguen por el monte. Lo que no esté cargado crece cuando alguien se acerque, también tras la victoria. */
        void extender(ServerLevel n, Salon s) {
            if (etapa < 4 || !fresca && etapa != 7) return;
            if (faltan == null) {
                faltan = Raices.trozos(casa);
                faltan.removeAll(crecidos);
            }
            if (faltan.isEmpty()) return;
            boolean ola = etapa == 4 && jefe != null && reloj < BROTAN + 60;
            int hechos = 0;
            for (var i = faltan.iterator(); i.hasNext() && hechos < 4; ) {
                long t = i.next();
                var trozo = s.deudas.containsKey(t) ? null : n.getChunkSource().getChunkNow(net.minecraft.world.level.ChunkPos.getX(t), net.minecraft.world.level.ChunkPos.getZ(t));
                if (trozo == null) continue;
                i.remove();
                crecidos.add(t);
                hechos++;
                s.setDirty();
                for (Raices.Brote b : Raices.crecer(n, trozo, casa, etapa == 7)) {
                    BlockPos rel = b.donde().subtract(casa);
                    if (ola) cola.add(new Tarea(n.getGameTime() + Math.max(1, BROTAN + b.cuando() - reloj), orden++, rel, b.que(), true));
                    else {
                        alzar(n, rel);
                        poner(n, rel, b.que(), true);
                    }
                }
            }
        }

        private void hacer(ServerLevel n, Salon s) {
            long ahora = n.getGameTime();
            // como mucho 1500 bloques por tick: ni un tirón
            for (int i = 0; i < 1500 && !cola.isEmpty() && cola.peek().cuando <= ahora; i++) {
                if (aplicar(n, cola.poll())) s.setDirty();
            }
        }

        private boolean aplicar(ServerLevel n, Tarea t) {
            BlockState que = t.que;
            // por el hueco que abrió el hada entra el cielo: nada de lo que se seque después lo vuelve a tapar
            if (etapa >= 4 && forma().boca.contains(t.donde) && (que == null || !que.isAir())) {
                if (etapa > 4 || que == null || que.is(Bosque.MARCHITAS.get()) || que.is(Bosque.MARCHITO.get())) return false;
            }
            if (que != null && (que.is(Bosque.RAIZ.get()) || que.is(Bosque.MINERAL.get()))) {
                alzar(n, t.donde);
                if (t.forzar && n.random.nextInt(que.is(Bosque.MINERAL.get()) ? 1 : 45) == 0) {
                    Vec3 p = Vec3.atCenterOf(casa.offset(t.donde));
                    var salta = que.is(Bosque.MINERAL.get()) ? Beasts.DESTELLO.get() : new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ROOTED_DIRT.defaultBlockState());
                    for (ServerPlayer j : n.players()) n.sendParticles(j, salta, true, p.x, p.y + 0.6, p.z, 12, 0.8, 0.5, 0.8, 0.15);
                }
                // la savia corre por la punta que avanza: así se la ve crecer de lejos
                if (t.forzar && etapa == 4 && n.random.nextInt(9) == 0) {
                    Vec3 p = Vec3.atCenterOf(casa.offset(t.donde));
                    for (ServerPlayer j : n.players()) n.sendParticles(j, Beasts.DESTELLO.get(), true, p.x, p.y + 0.9, p.z, 3, 0.5, 0.3, 0.5, 0.02);
                }
            }
            if (que == null) {
                Cambio c = cambios.get(casa.offset(t.donde));
                if (c == null) return false;
                que = c.antes;
                if (!que.getCollisionShape(n, casa.offset(t.donde)).isEmpty()) alzar(n, t.donde);
            }
            // el borde solo cede si queda fondo debajo: si no, se vería el vacío
            if (que.isAir() && t.donde.getY() == -1 && Forma.dentro(t.donde) && n.getBlockState(casa.offset(t.donde.below())).getCollisionShape(n, casa.offset(t.donde.below())).isEmpty()) return false;
            return poner(n, t.donde, que, t.forzar);
        }

        /** Una hoja se suelta; las que tapaba también están secas. */
        private void cae(ServerLevel n, BlockPos p, int cuando) {
            for (var d : net.minecraft.core.Direction.values()) {
                BlockPos v = p.relative(d);
                BlockState b = Plano.obtener().en(v.getX(), v.getY() + BASE, v.getZ());
                BlockState hay = n.getBlockState(casa.offset(v));
                if (b != null && (b.is(Bosque.HOJAS.get()) || b.is(Bosque.HOJAS_FLOR.get())) && (hay.is(Bosque.HOJAS.get()) || hay.is(Bosque.HOJAS_FLOR.get()))) luego(n, v, hoja(Bosque.MARCHITAS.get()), Math.max(0, cuando - 2));
            }
            luego(n, p, Blocks.AIR.defaultBlockState(), cuando);
        }

        /** Sube a quien esté donde va a aparecer un bloque. */
        private void alzar(ServerLevel n, BlockPos rel) {
            AABB caja = new AABB(casa.offset(rel));
            for (LivingEntity e : n.getEntitiesOfClass(LivingEntity.class, caja, x -> !x.isSpectator())) if (e.getY() < caja.maxY && e.getY() > caja.minY - 1) e.teleportTo(e.getX(), caja.maxY + 0.01, e.getZ());
        }

        // ---------- cambios de etapa ----------

        private void entrar(ServerLevel n, int etapa) {
            Forma f = forma();
            RandomSource r = n.random;
            Vec3 c = centro();
            switch (etapa) {
                case 1 -> cerrar = true;
                case 2 -> {
                    cine(n, CINE_FURIA, 112, "roar");
                    sonar(n, c.add(f.trono), "creak", 3, 0.7F);
                    for (BlockPos p : f.saviaFuera) luego(n, p, Bosque.AMBAR.get().defaultBlockState(), 40 + (int) ((p.getY() + Plano.SALON) * 0.95) + r.nextInt(5));
                    for (BlockPos p : f.hojasFuera) if (r.nextInt(12) == 0) luego(n, p, hoja(Bosque.MARCHITAS.get()), 60 + r.nextInt(50));
                    // la savia se enciende en ámbar desde el trono hacia la puerta
                    for (BlockPos p : f.savia) luego(n, p, Bosque.AMBAR.get().defaultBlockState(), (int) (Vec3.atLowerCornerOf(p).distanceTo(f.trono) * 1.3));
                    for (int i = 0; i < f.faroles.size(); i++) {
                        BlockPos p = f.faroles.get(i);
                        int cuando = 30 + i * 22;
                        soltar.add(new long[]{n.getGameTime() + cuando, i});
                        luego(n, p, Blocks.AIR.defaultBlockState(), cuando + Escena.AVISO);
                        for (BlockPos k : f.cadenas) if (k.getX() == p.getX() && k.getZ() == p.getZ()) luego(n, k, Blocks.AIR.defaultBlockState(), cuando + Escena.AVISO);
                    }
                    for (int i = 0; i < 3; i++) agrietar(n, azarEn(n, 14, 0), 3);
                }
                case 3 -> {
                    limpiar(n);
                    soltar.clear();
                    cine(n, CINE_CAPULLO, 98, null);
                    apagar(n, 12);
                    // el tronco se apaga de abajo arriba: todo sube hacia el rey
                    for (BlockPos p : f.saviaFuera) luego(n, p, Bosque.DORMIDA.get().defaultBlockState(), 6 + (int) ((p.getY() + Plano.SALON) * 0.75) + r.nextInt(4));
                    luces(n, 5, 6);
                }
                case 4 -> {
                    cine(n, CINE_FLORECE, 496, null);
                    // y por último la tierra se abre: salen las raíces con el metal dentro
                    BlockPos estrella = f.vetas.isEmpty() ? null : f.vetas.get(0);
                    for (var e : f.raices.entrySet()) {
                        // la veta que se enseña de cerca aparece al final, cuando la raíz se abre
                        boolean ultima = e.getKey().equals(estrella);
                        luego(n, e.getKey(), ultima ? Bosque.RAIZ.get().defaultBlockState() : e.getValue(), BROTAN + f.brota.get(e.getKey()));
                        if (ultima) {
                            luego(n, e.getKey(), e.getValue(), ABRE_VETA);
                            // un poco de luz delante, solo mientras se enseña
                            BlockPos luz = BlockPos.containing(Vec3.atCenterOf(estrella).add(f.desdeVeta.scale(0.3)));
                            luego(n, luz, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 9), ABRE_VETA - 34);
                            luego(n, luz, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15), ABRE_VETA);
                            volver(n, luz, ABRE_VETA + 50);
                        }
                    }
                    // la ola baja por la copa y el tronco hasta la aldea; detrás se abren las flores
                    for (var e : f.florido.entrySet()) if (!Forma.dentro(e.getKey()) && !f.boca.contains(e.getKey())) luego(n, e.getKey(), e.getValue(), 143 + (int) ((34 - e.getKey().getY()) * 0.42) + r.nextInt(4));
                    for (var e : f.flores.entrySet()) if (!f.boca.contains(e.getKey())) luego(n, e.getKey(), e.getValue(), 152 + (int) ((34 - e.getKey().getY()) * 0.45) + r.nextInt(12));
                    limpiar(n);
                    soltar.clear();
                    encima.clear();
                    for (BlockPos p : f.savia) luego(n, p, Bosque.SAVIA.get().defaultBlockState(), (int) (Vec3.atLowerCornerOf(p).length() * 1.6));
                    luces(n, 15, 20);
                    reverdecer(n);
                    // el techo se abre desde el centro, y por encima la copa
                    for (BlockPos p : f.techo) {
                        double d = Math.hypot(p.getX(), p.getZ());
                        int verde = ola(p);
                        BlockState en = f.florido.get(p);
                        if (en != null) luego(n, p, en, verde);
                        luego(n, p, Blocks.AIR.defaultBlockState(), Math.max(verde + 5, 90 + (int) (d * 5 + (p.getY() - 10) * 0.7 + r.nextInt(6))));
                    }
                    
                }
                case 5 -> {
                    sonar(n, c.add(0, 5, 0), "creak", 3.4F, 0.6F);
                    limpiar(n);
                    bajarIsla(n);
                    cine(n, CINE_MARCHITA, 156, "stun");
                    // la muerte baja por la copa, y muchas hojas se sueltan
                    for (BlockPos p : f.hojasFuera) {
                        int cuando = 38 + (int) ((34 - p.getY()) * 1.05) + r.nextInt(10), k = r.nextInt(20);
                        if (k < 4) cae(n, p, cuando);
                        else luego(n, p, hoja(Bosque.MARCHITAS.get()), cuando);
                    }
                    for (BlockPos p : f.saviaFuera) if (r.nextInt(8) > 0) luego(n, p, Bosque.DORMIDA.get().defaultBlockState(), 60 + r.nextInt(50));
                    // el fuego que mató al bosque vuelve a barrer la hierba, del centro a la pared
                    for (BlockPos p : f.suelo) {
                        int cuando = 2 + (int) (Math.hypot(p.getX(), p.getZ()) / 0.75);
                        volver(n, p.above(), cuando);
                        volver(n, p, cuando);
                    }
                    for (var col : f.columnas) for (BlockPos p : col) volver(n, p, 8 + p.getY() / 2);
                    if (cerrada) for (BlockPos p : f.puerta) luego(n, p, Bosque.MARCHITO.get().defaultBlockState(), 20 + r.nextInt(20));
                    // el árbol entero pierde la flor: pétalos y racimos se sueltan, el tronco se seca de arriba abajo
                    for (BlockPos p : f.flores.keySet()) volver(n, p, 36 + (int) ((34 - p.getY()) * 0.7) + r.nextInt(14));
                    Set<BlockPos> aparte = new HashSet<>(f.hojasFuera);
                    aparte.addAll(f.hojas);
                    aparte.addAll(f.madera);
                    aparte.addAll(f.savia);
                    aparte.addAll(f.suelo);
                    for (var e : f.florido.entrySet()) {
                        BlockPos p = e.getKey();
                        if (aparte.contains(p)) continue;
                        if (Forma.dentro(p)) {
                            volver(n, p, 10 + Math.max(0, p.getY()));
                            continue;
                        }
                        int cuando = 44 + (int) ((34 - p.getY()) * 0.75) + r.nextInt(8);
                        BlockState era = Plano.obtener().en(p.getX(), p.getY() + BASE, p.getZ());
                        if (era.is(Bosque.LENO.get()) && r.nextInt(10) < 7) luego(n, p, Bosque.MARCHITO.get().defaultBlockState(), cuando);
                        else if (era.is(Bosque.LIANA.get()) && r.nextInt(3) > 0) luego(n, p, Blocks.AIR.defaultBlockState(), cuando);
                        else if (era.is(Bosque.HOJAS.get()) || era.is(Bosque.HOJAS_FLOR.get())) luego(n, p, hoja(Bosque.MARCHITAS.get()), cuando);
                        else volver(n, p, cuando);
                    }
                    for (BlockPos p : f.savia) luego(n, p, (r.nextInt(5) < 3 ? Bosque.DORMIDA : Bosque.AMBAR).get().defaultBlockState(), 36 + r.nextInt(50));
                    for (BlockPos p : f.hojas) luego(n, p, r.nextInt(10) < 8 ? hoja(Bosque.MARCHITAS.get()) : null, 20 + (int) (Math.hypot(p.getX(), p.getZ()) * 0.6) + p.getY() * 2 + r.nextInt(50));
                    for (BlockPos p : f.madera) luego(n, p, r.nextInt(10) < 7 ? Bosque.MARCHITO.get().defaultBlockState() : null, 20 + p.getY() * 5 + r.nextInt(40));
                    luces(n, 11, 40);
                    // el borde del suelo se hunde dando la vuelta al salón; antes pone un fondo, para que nadie caiga al vacío
                    double desde = Plano.obtener().puerta() + Math.PI / 3;
                    for (BlockPos p : f.pozo) {
                        int cuando = 112 + (int) (Math.abs(Math.IEEEremainder(Math.atan2(p.getZ(), p.getX()) - desde, Math.PI * 2)) * 12) + r.nextInt(5);
                        luego(n, p.below(), (r.nextInt(6) == 0 ? Bosque.AMBAR : Bosque.AGRIETADO).get().defaultBlockState(), cuando);
                        luego(n, p, Blocks.AIR.defaultBlockState(), cuando + 1);
                    }
                }
                case 6 -> {
                    limpiar(n);
                    bajarIsla(n);
                    // las raíces levantan el borde: detrás de las columnas tiene que haber suelo
                    for (BlockPos p : f.pozo) {
                        int cuando = 4 + r.nextInt(22);
                        volver(n, p, cuando);
                        volver(n, p.below(), cuando + 1);
                    }
                    apagar(n, 45);
                    luces(n, 3, 40);
                    refugios(n);
                }
                case 7 -> {
                    limpiar(n);
                    abrir(n);
                    cerrar = false;
                    Renacer.ganar(n, casa);
                    muerto = null;
                    pintarAlba(n);
                    sonar(n, c.add(0, 6, 0), "dawn", 3, 1);
                    long hora = n.getDayTime() % 24000;
                    // las hojas que quedaban siguen cayendo mientras se hace de día
                    for (BlockPos p : f.hojasFuera) if (r.nextInt(5) < 2) cae(n, p, 100 + r.nextInt(190));
                    alba = n.dimension() == Level.OVERWORLD && hora > 12000 && hora < 23800;
                }
                default -> {
                }
            }
        }

        private static final int BROTAN = 206, ABRE_VETA = 456;

        /** La tierra tiembla y salta donde va asomando cada raíz. */
        private void brotan(ServerLevel n) {
            int t = reloj - BROTAN;
            Vec3 m = centro().add(Forma.cauce(forma().raizMayor, 0.5, 0));
            if (t % 40 == 0 && t < 220) sonar(n, m, "roots", 3, 0.65F + t * 0.002F);
            if (t % 23 == 11 && t < 220) sonar(n, m, "creak", 2.6F, 0.7F + n.random.nextFloat() * 0.2F);
            if (!forma().vetas.isEmpty() && reloj >= ABRE_VETA - 14 && reloj <= ABRE_VETA) {
                Vec3 v = Vec3.atCenterOf(casa.offset(forma().vetas.get(0)));
                if (reloj == ABRE_VETA - 14) sonar(n, v, "creak", 2.4F, 1.1F);
                if (reloj == ABRE_VETA) sonar(n, v, "heart", 2.6F, 1.35F);
                var corteza = new BlockParticleOption(ParticleTypes.BLOCK, Bosque.RAIZ.get().defaultBlockState());
                for (ServerPlayer j : n.players()) n.sendParticles(j, reloj == ABRE_VETA ? Beasts.DESTELLO.get() : corteza, true, v.x, v.y, v.z, reloj == ABRE_VETA ? 90 : 9, 0.5, 0.5, 0.5, reloj == ABRE_VETA ? 0.18 : 0.08);
            }
            var tierra = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ROOTED_DIRT.defaultBlockState());
            for (var e : forma().brota.entrySet()) {
                BlockPos p = casa.offset(e.getKey());
                boolean veta = forma().raices.get(e.getKey()).is(Bosque.MINERAL.get());
                if (e.getValue() != t || !veta && (e.getKey().getY() > -BASE + 2 || n.random.nextInt(7) > 0)) continue;
                for (ServerPlayer j : n.players()) n.sendParticles(j, veta ? Beasts.DESTELLO.get() : tierra, true, p.getX() + 0.5, p.getY() + 0.6, p.getZ() + 0.5, veta ? 14 : 8, 0.6, 0.4, 0.6, 0.12);
            }
        }

        /** Faroles que quedan por soltarse: cuándo y cuál. */
        private final List<long[]> soltar = new ArrayList<>();

        private static BlockState hoja(Block b) {
            return b.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        }

        /** La savia se duerme, de la puerta hacia el trono. */
        private void apagar(ServerLevel n, int tarda) {
            Vec3 t = forma().trono;
            for (BlockPos p : forma().savia) luego(n, p, Bosque.DORMIDA.get().defaultBlockState(), (int) (tarda * (1 - Math.min(1, Vec3.atLowerCornerOf(p).distanceTo(t) / 44))));
        }

        private void luces(ServerLevel n, int nivel, int tarda) {
            for (BlockPos p : forma().luces) luego(n, p, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, nivel), n.random.nextInt(tarda));
        }

        /** Antes del último rayo solo brilla el suelo que queda a cubierto: detrás de cada columna, mirando desde el trono. */
        private void refugios(ServerLevel n) {
            Vec3 desde = forma().trono.scale(16.3 / 18.5);
            for (Vec3 col : forma().centros) {
                Vec3 d = col.subtract(desde).normalize();
                for (BlockPos p : forma().suelo) {
                    Vec3 v = new Vec3(p.getX(), 0, p.getZ()).subtract(col);
                    double tras = v.dot(d), lado = v.subtract(d.scale(tras)).length();
                    if (tras > 1.6 && tras < 4.4 && lado < 1.1) luego(n, p, Bosque.SAVIA.get().defaultBlockState(), 56 + n.random.nextInt(14));
                }
            }
        }

        // ---------- la puerta ----------

        private void puerta(ServerLevel n, List<ServerPlayer> gente) {
            if (!cerrar) return;
            boolean paso = false, fuera = false;
            double g = Plano.obtener().puerta();
            Vec3 hueco = centro().add(Math.cos(g) * 23.5, 0, Math.sin(g) * 23.5);
            for (ServerPlayer p : n.players()) {
                if (p.isSpectator() || !p.isAlive() || Math.abs(p.getY() - casa.getY()) > 6) continue;
                double d = p.position().subtract(centro()).horizontalDistance(), h = p.position().subtract(hueco).horizontalDistance();
                if (h < 3.4 && d > 21 && d < 25.3) paso = true;
                if (h < 5 && d >= 24.4) fuera = true;
            }
            sinNadie = gente.isEmpty() ? sinNadie + 1 : 0;
            if (cerrada) {
                // quien espera fuera puede entrar a ayudar; y si dentro no queda nadie, se abre
                llaman = fuera ? llaman + 1 : 0;
                if (sinNadie > 60 || llaman > 30) {
                    abrir(n);
                    entreabierta = 50;
                }
                return;
            }
            if (entreabierta > 0) entreabierta--;
            if (paso || gente.isEmpty() || entreabierta > 0) return;
            cerrada = true;
            sonar(n, hueco, "roots", 2.6F, 1);
            for (BlockPos p : forma().puerta) {
                BlockState b = (Math.sin(p.getX() * 1.3 + p.getY() * 0.9 + p.getZ() * 1.7) > 0.72 ? Bosque.SAVIA : (p.getX() + p.getY() * 2 + p.getZ()) % 3 == 0 ? Bosque.LENO_PELADO : Bosque.LENO).get().defaultBlockState();
                cola.add(new Tarea(n.getGameTime() + 3 + p.getY() * 3 + n.random.nextInt(4), orden++, p, b, true));
            }
        }

        private void abrir(ServerLevel n) {
            if (!cerrada) return;
            cerrada = false;
            llaman = 0;
            Set<BlockPos> hueco = new HashSet<>(forma().puerta);
            cola.removeIf(t -> hueco.contains(t.donde));
            for (BlockPos p : forma().puerta) volver(n, p, (8 - p.getY()) * 2 + n.random.nextInt(3));
            double g = Plano.obtener().puerta();
            sonar(n, centro().add(Math.cos(g) * 23, 2, Math.sin(g) * 23), "roots", 2, 1.2F);
        }

        // ---------- etapa 2: grietas y faroles ----------

        void agrietar(ServerLevel n, Vec3 en, double radio) {
            Vec3 c = en.subtract(centro());
            int hay = 0;
            for (Cambio k : cambios.values()) if (k.puesto.is(Bosque.AGRIETADO.get())) hay++;
            double giro = n.random.nextDouble() * 6;
            boolean suena = false;
            for (BlockPos p : forma().suelo) {
                double dx = p.getX() - c.x, dz = p.getZ() - c.z, d = Math.hypot(dx, dz);
                if (d > radio || d > 1.2 && Math.sin(Math.atan2(dz, dx) * 5 + giro + d * 0.35) < 0.55 || ++hay > MAX_GRIETAS) continue;
                luego(n, p, Bosque.AGRIETADO.get().defaultBlockState(), (int) (d * 1.5));
                suena = true;
            }
            if (suena) sonar(n, en, "creak", 1.6F, 0.95F + n.random.nextFloat() * 0.15F);
        }

        /** Quedarse quieto sobre una grieta despierta la raíz de debajo. */
        private void enGrietas(ServerLevel n, List<ServerPlayer> gente) {
            soltar.removeIf(s -> {
                if (n.getGameTime() < s[0]) return false;
                BlockPos p = casa.offset(forma().faroles.get((int) s[1]));
                Escena.poner(jefe, Escena.Tipo.FAROL, new Vec3(p.getX() + 0.5, casa.getY(), p.getZ() + 0.5), p.getY() - casa.getY());
                return true;
            });
            if (reloj % 4 != 0) return;
            for (ServerPlayer p : gente) {
                if (!p.onGround() || !n.getBlockState(BlockPos.containing(p.getX(), p.getY() - 0.4, p.getZ())).is(Bosque.AGRIETADO.get())) {
                    encima.computeIfPresent(p.getUUID(), (k, v) -> v > 4 ? v - 4 : null);
                    continue;
                }
                int v = encima.merge(p.getUUID(), 4, Integer::sum);
                n.sendParticles(ParticleTypes.SMOKE, p.getX(), p.getY() + 0.1, p.getZ(), 2, 0.3, 0, 0.3, 0.01);
                if (v < 24) continue;
                encima.put(p.getUUID(), -16);
                Raiz.brotar(jefe, p.position().add(0, 0.5, 0), 11, 9);
            }
        }

        // ---------- etapa 3: el árbol a oscuras late hacia el rey ----------

        private void capullo(ServerLevel n) {
            if (reloj < 14 || reloj > 96) return;
            int t = (reloj - 14) % 27;
            if (t == 0) {
                sonar(n, centro(), "heartbeat", 3, 0.8F + reloj * 0.004F);
                Vec3 rey = jefe.position().subtract(centro()).multiply(1, 0, 1);
                for (BlockPos p : forma().savia) {
                    if (p.getY() != -1) continue;
                    int cuando = (int) (Math.max(0, 20 - Vec3.atLowerCornerOf(p).subtract(rey).horizontalDistance()) * 0.9);
                    luego(n, p, Bosque.SAVIA.get().defaultBlockState(), cuando);
                    luego(n, p, Bosque.DORMIDA.get().defaultBlockState(), cuando + 6);
                }
            }
            // la luz corre por el suelo en un anillo que se cierra sobre él
            double radio = Math.max(1.5, 21 - t * 0.95);
            for (int i = 0; i < 26; i++) {
                double g = i * Math.PI / 13 + t * 0.05;
                Vec3 p = jefe.position().add(Math.cos(g) * radio, 0, Math.sin(g) * radio);
                if (p.subtract(centro()).horizontalDistance() < 21) chispa(n, Beasts.DESTELLO.get(), new Vec3(p.x, casa.getY() + 0.15, p.z));
            }
        }

        // ---------- el corazón ----------

        private void corazon(ServerLevel n) {
            if (corazon != null && !corazon.isRemoved() || reloj < 60) return;
            double g = Plano.obtener().puerta();
            // sale del respaldo, por encima del asiento, mirando a la puerta
            Vec3 p = centro().add(-Math.cos(g) * 19.5, 2.7, -Math.sin(g) * 19.5);
            corazon = Escena.poner(jefe, Escena.Tipo.CORAZON, p, (float) Math.toDegrees(g) - 90);
            sonar(n, p, "roots", 1.8F, 1.3F);
            n.sendParticles(Beasts.DESTELLO.get(), p.x, p.y + 1, p.z, 60, 0.6, 0.6, 0.6, 0.15);
        }

        // ---------- etapas 4 y 5 ----------

        private Vec3 azarEn(ServerLevel n, double radio, double alto) {
            double g = n.random.nextDouble() * Math.PI * 2, d = Math.sqrt(n.random.nextDouble()) * radio;
            return centro().add(Math.cos(g) * d, alto, Math.sin(g) * d);
        }

        private boolean lejosDeColumnas(Vec3 p, double cuanto) {
            Vec3 v = p.subtract(centro());
            for (Vec3 c : forma().centros) if (v.subtract(c).horizontalDistance() < cuanto) return false;
            return v.subtract(forma().trono).horizontalDistance() > 5;
        }

        private void flores(ServerLevel n, List<ServerPlayer> gente) {
            if (gente.isEmpty() || reloj < 90 || reloj % 110 != 0) return;
            var hay = n.getEntitiesOfClass(Escena.class, new AABB(casa).inflate(24, 6, 24), e -> e.tipo() == Escena.Tipo.CURA || e.tipo() == Escena.Tipo.BOMBA);
            // marchito ya casi no salen flores buenas
            int cada = etapa == 4 ? 2 : 4, nueva = reloj / 110;
            for (int k = 0; k < (etapa == 4 ? 1 : 2) && hay.size() + k < MAX_FLORES; k++) for (int i = 0; i < 12; i++) {
                Vec3 p = azarEn(n, 17, 0);
                if (!lejosDeColumnas(p, 3.5) || !n.getBlockState(BlockPos.containing(p)).getCollisionShape(n, BlockPos.containing(p)).isEmpty() || gente.stream().anyMatch(j -> j.position().distanceTo(p) < 4) || hay.stream().anyMatch(o -> o.position().distanceTo(p) < 4)) continue;
                Escena.poner(jefe, (nueva + k) % cada == 0 ? Escena.Tipo.CURA : Escena.Tipo.BOMBA, p, 0);
                break;
            }
        }

        private void ramas(ServerLevel n, List<ServerPlayer> gente) {
            if (gente.isEmpty() || reloj < 100 || reloj % 46 != 0) return;
            ServerPlayer p = gente.get(n.random.nextInt(gente.size()));
            for (int i = 0; i < 10; i++) {
                Vec3 v = p.position().add(n.random.nextGaussian() * 2, 0, n.random.nextGaussian() * 2);
                if (v.subtract(centro()).horizontalDistance() > 18.5 || !lejosDeColumnas(v, 3)) continue;
                Vec3 s = BestiaEntity.suelo(n, new Vec3(v.x, casa.getY() + 3, v.z), 5);
                if (s == null) continue;
                Escena.poner(jefe, Escena.Tipo.RAMA, s, 13);
                sonar(n, s.add(0, 10, 0), "split", 1.4F, 0.95F + n.random.nextFloat() * 0.15F);
                return;
            }
        }

        private void enPozo(ServerLevel n, List<ServerPlayer> gente) {
            if (reloj % 15 != 0) return;
            for (ServerPlayer p : gente) {
                if (p.getY() > casa.getY() - 0.4 || p.getY() < casa.getY() - 1.5 || p.position().subtract(centro()).horizontalDistance() < 18.7) continue;
                if (p.hurt(n.damageSources().mobAttack(jefe), 3)) p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 0));
                n.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ROOTED_DIRT.defaultBlockState()), p.getX(), p.getY() + 0.2, p.getZ(), 14, 0.3, 0.1, 0.3, 0.1);
            }
        }

        /** Saltan astillas y tierra justo donde está cediendo el borde. */
        private void hundir(ServerLevel n) {
            double desde = Plano.obtener().puerta() + Math.PI / 3, va = (reloj - 112) / 12.0;
            if (reloj % 12 == 0) sonar(n, centro(), "creak", 2.4F, 0.75F);
            var trozos = new BlockParticleOption(ParticleTypes.BLOCK, Bosque.LENO.get().defaultBlockState());
            for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 5; i++) {
                double g = desde + s * (va + n.random.nextDouble() * 0.12), d = 19.4 + n.random.nextDouble() * 2.4;
                Vec3 p = centro().add(Math.cos(g) * d, 0.1, Math.sin(g) * d);
                for (ServerPlayer j : n.players()) {
                    n.sendParticles(j, trozos, true, p.x, p.y, p.z, 9, 0.4, 0.2, 0.4, 0.15);
                    n.sendParticles(j, ParticleTypes.CAMPFIRE_COSY_SMOKE, true, p.x, p.y, p.z, 1, 0.3, 0.1, 0.3, 0.01);
                }
            }
        }

        // ---------- raíces que levantan el suelo ----------

        private static final int SUBE = 24, ALTO_ISLA = 3, AGUANTA = 190;
        private static final double RADIO_ISLA = 2.4;

        private void isla(ServerLevel n) {
            if (isla == null) {
                if (reloj < 150 || reloj % 60 != 0 || n.random.nextInt(3) == 0) return;
                for (int i = 0; i < 12; i++) {
                    Vec3 p = azarEn(n, 13, 0);
                    if (p.subtract(centro()).horizontalDistance() < 4 || !lejosDeColumnas(p, 6) || p.distanceTo(jefe.position()) < 5) continue;
                    isla = BlockPos.containing(p).subtract(casa);
                    isla = new BlockPos(isla.getX(), 0, isla.getZ());
                    islaDesde = 0;
                    sonar(n, p, "roots", 1.6F, 1.15F);
                    return;
                }
                return;
            }
            int t = ++islaDesde;
            Vec3 c = casa.offset(isla).getBottomCenter();
            if (t < SUBE) {
                for (int i = 0; i < 10; i++) {
                    double g = i * Math.PI / 5 + t * 0.1;
                    n.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Bosque.LENO.get().defaultBlockState()), c.x + Math.cos(g) * RADIO_ISLA, c.y + 0.1, c.z + Math.sin(g) * RADIO_ISLA, 1, 0.1, 0, 0.1, 0.02);
                }
                return;
            }
            int sube = (t - SUBE) / 5;
            if ((t - SUBE) % 5 == 0 && sube < ALTO_ISLA) capa(n, sube, true);
            int bajando = t - SUBE - ALTO_ISLA * 5 - AGUANTA;
            if (bajando >= 0 && bajando % 6 == 0) {
                int y = ALTO_ISLA - 1 - bajando / 6;
                if (y >= 0) capa(n, y, false);
                else isla = null;
            }
        }

        private void capa(ServerLevel n, int y, boolean pone) {
            Vec3 c = casa.offset(isla).getBottomCenter();
            if (pone) for (LivingEntity e : n.getEntitiesOfClass(LivingEntity.class, new AABB(casa.offset(isla)).inflate(3, 4, 3), x -> !x.isSpectator())) {
                if (e.position().subtract(c).horizontalDistance() < RADIO_ISLA + 0.6 + e.getBbWidth() / 2 && e.getY() < casa.getY() + y + 1 && e.getY() > casa.getY() + y - 0.6) e.teleportTo(e.getX(), casa.getY() + y + 1.02, e.getZ());
            }
            for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
                double d = Math.hypot(x, z);
                if (d > RADIO_ISLA) continue;
                BlockPos p = isla.offset(x, y, z);
                if (pone) poner(n, p, (etapa == 4 ? y == ALTO_ISLA - 1 && d < 1.9 ? Blocks.MOSS_BLOCK : Blocks.OAK_WOOD : (d < 1 ? Bosque.RUNICO : d > 1.9 ? Bosque.LENO : Bosque.LENO_PELADO).get()).defaultBlockState(), false);
                else {
                    Cambio k = cambios.get(casa.offset(p));
                    if (k != null) poner(n, p, k.antes, false);
                }
            }
            sonar(n, c, "creak", 0.9F, 1.3F);
        }

        private void bajarIsla(ServerLevel n) {
            if (isla == null) return;
            for (int y = ALTO_ISLA - 1; y >= 0; y--) capa(n, y, false);
            isla = null;
        }

        // ---------- la luna y el bosque de antes ----------

        private void luna(ServerLevel n) {
            if (reloj < 120 || reloj % 3 != 0) return;
            Vec3 p = azarEn(n, 6.5, 16);
            chispa(n, n.random.nextInt(3) == 0 ? Beasts.PETALO.get() : Beasts.HOJILLA.get(), p);
        }

        private static int ola(BlockPos p) {
            return 58 + (int) (Math.hypot(p.getX(), p.getZ()) * 1.1 + Math.max(0, Math.min(p.getY(), 20)) * 0.6);
        }

        /** Con el hada vuelve el bosque de antes del fuego, desde el centro. Se queda hasta la furia. */
        private void reverdecer(ServerLevel n) {
            Forma f = forma();
            RandomSource r = n.random;
            Block[] flores = {Blocks.ALLIUM, Blocks.CORNFLOWER, Blocks.LILY_OF_THE_VALLEY, Blocks.PINK_TULIP, Blocks.SHORT_GRASS, Blocks.FERN};
            Set<BlockPos> techo = new HashSet<>(f.techo);
            Map<BlockPos, BlockState> verde = new HashMap<>();
            for (BlockPos p : f.suelo) {
                verde.put(p, (r.nextInt(4) == 0 ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK).defaultBlockState());
                if (r.nextInt(5) == 0 && n.isEmptyBlock(casa.offset(p.above()))) verde.put(p.above(), flores[r.nextInt(flores.length)].defaultBlockState());
            }
            for (BlockPos p : f.hojas) if (!techo.contains(p)) verde.put(p, hoja(r.nextInt(4) == 0 ? Bosque.HOJAS_BROTE.get() : r.nextInt(3) == 0 ? Bosque.RACIMO.get() : Blocks.OAK_LEAVES));
            for (BlockPos p : f.madera) if (p.getY() > 0 && !techo.contains(p)) verde.put(p, Blocks.OAK_WOOD.defaultBlockState());
            for (var col : f.columnas) for (BlockPos p : col) verde.put(p, (p.getY() % 5 == 2 ? Blocks.MOSS_BLOCK : Blocks.OAK_WOOD).defaultBlockState());
            // el resto del salón (zócalo, trono, savia) toma el color del árbol en flor
            for (var e : f.florido.entrySet()) if (Forma.dentro(e.getKey()) && !techo.contains(e.getKey())) verde.putIfAbsent(e.getKey(), e.getValue());
            if (cerrada) for (BlockPos p : f.puerta) verde.put(p, Blocks.OAK_WOOD.defaultBlockState());
            for (var e : verde.entrySet()) luego(n, e.getKey(), e.getValue(), ola(e.getKey()));
        }

        /** Parejas de luces que bailan donde bailaban las hadas. */
        private void bailan(ServerLevel n) {
            if (reloj < 90 || reloj % 2 != 0) return;
            double t = reloj;
            for (int i = 0; i < 4; i++) {
                double g = t * 0.03 + i * Math.PI / 2, r = 12 + 3 * Math.sin(t * 0.05 + i), h = 2.2 + Math.sin(t * 0.1 + i * 2);
                for (int l = -1; l <= 1; l += 2) chispa(n, l > 0 ? Beasts.PETALO.get() : Beasts.DESTELLO.get(), centro().add(Math.cos(g) * r + Math.cos(t * 0.25 * l + l) * 0.7, h, Math.sin(g) * r + Math.sin(t * 0.25 * l + l) * 0.7));
            }
        }

        private void anillo(ServerLevel n, double radio, ParticleOptions que) {
            if (radio < 22) for (int i = 0; i < 40; i++) chispa(n, que, centro().add(Math.cos(i * Math.PI / 20) * radio, 0.3 + n.random.nextDouble() * 1.5, Math.sin(i * Math.PI / 20) * radio));
        }

        // ---------- etapa 7: amanece ----------

        private void pintarAlba(ServerLevel n) {
            Forma f = forma();
            for (BlockPos p : f.puerta) volver(n, p, 0);
            for (BlockPos p : f.pozo) {
                volver(n, p, 0);
                volver(n, p.below(), 1);
            }
            // el árbol muere con su rey: ni una hoja ni un tronco vivos; en el salón quedan unas brasas de savia
            for (BlockPos p : f.savia) luego(n, p, (n.random.nextInt(4) == 0 ? Bosque.AMBAR : Bosque.DORMIDA).get().defaultBlockState(), 60 + (int) (Vec3.atLowerCornerOf(p).length() * 3));
            Set<BlockPos> vivos = new HashSet<>(f.florido.keySet());
            for (var l : List.of(f.hojas, f.hojasFuera, f.madera, f.saviaFuera)) vivos.addAll(l);
            f.columnas.forEach(vivos::addAll);
            for (BlockPos p : vivos) {
                BlockState hay = n.getBlockState(casa.offset(p)), era = Plano.obtener().en(p.getX(), p.getY() + BASE, p.getZ());
                // lo que aún estuviera en flor cuenta como lo que era
                if (era != null && !hay.isAir() && (Bosque.florida(hay) || !net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(hay.getBlock()).getNamespace().equals(Beasts.MODID))) hay = era;
                Block seco = hay.is(Bosque.HOJAS.get()) || hay.is(Bosque.HOJAS_FLOR.get()) ? Bosque.MARCHITAS.get() : hay.is(Bosque.LENO.get()) ? Bosque.MARCHITO.get()
                        : hay.is(Bosque.SAVIA.get()) && !Forma.dentro(p) ? Bosque.DORMIDA.get() : hay.is(Bosque.LIANA.get()) ? Blocks.AIR : null;
                if (seco != null) luego(n, p, seco instanceof LeavesBlock ? hoja(seco) : seco.defaultBlockState(), 20 + (int) Math.max(0, (34 - p.getY()) * 1.4) + n.random.nextInt(40));
            }
            for (BlockPos p : f.techo) luego(n, p, Blocks.AIR.defaultBlockState(), 0);
            // muerto el rey, el metal despierta y ya se puede picar (el que falte ya se lo llevó alguien)
            BlockState viva = Bosque.MINERAL.get().defaultBlockState(), dormida = viva.setValue(Bosque.Mineral.VIVO, false);
            for (var e : cambios.entrySet()) {
                if (e.getValue().puesto != dormida) continue;
                BlockPos p = e.getKey();
                if (n.isLoaded(p)) {
                    if (n.getBlockState(p) == dormida) luego(n, p.subtract(casa), viva, 150 + n.random.nextInt(50));
                } else {
                    de(n).cambiar(n, p, dormida, viva);
                    e.setValue(new Cambio(e.getValue().antes, viva));
                }
            }
            luces(n, 13, 100);
            reloj = 0;
        }

        private void amanecer(ServerLevel n) {
            if (jefe == null) reloj++;
            // el trono se parte y detrás aparece la cámara de la Reina
            if (!camara && reloj >= 300) {
                Camara.levanta(n, casa);
                camara = true;
                abre = 0;
                de(n).setDirty();
            }
            if (camara && abre >= 0 && abre <= 60) {
                if (abre % 10 == 0) {
                    Camara.abre(n, casa, abre / 60.0);
                    sonar(n, centro().add(Camara.fondo().scale(20)), abre % 20 == 0 ? "roots" : "creak", 2, 0.7F + abre * 0.004F);
                }
                if (++abre > 60) {
                    abre = -1;
                    sonar(n, centro().add(Camara.fondo().scale(20)), "memory", 2, 0.8F);
                }
            }
            if (reloj > 420) {
                rebrotar(n);
                return;
            }
            if (reloj == 104) cine(n, CINE_ALBA, 190, null);
            if (alba && reloj > 80) {
                long dia = n.getDayTime(), hora = dia % 24000;
                if (hora >= 23800 || hora < 12000) alba = false;
                else n.setDayTime(dia + Math.min(90, 23800 - hora));
            }
            // haces de luz dorada que bajan por el techo abierto
            if (reloj > 60) for (int i = 0; i < 5; i++) {
                double g = i * Math.PI * 2 / 5, y = n.random.nextDouble() * 16;
                Vec3 p = centro().add(Math.cos(g) * (2 + (16 - y) * 0.35), y, Math.sin(g) * (2 + (16 - y) * 0.35));
                for (ServerPlayer j : n.players()) n.sendParticles(j, ParticleTypes.END_ROD, true, p.x, p.y, p.z, 1, 0.3, 0.3, 0.3, 0.002);
            }
        }

        // ---------- el árbol vuelve a florecer ----------

        /** Cuándo se secó (reloj del mundo y hora del día), o null si aún no ha acabado de secarse. */
        long[] muerto;
        /** Si ya está levantada la cámara de la Reina, y por dónde va el trono al abrirse. */
        boolean camara;
        private int abre = 60;
        private List<Yema> yemas;
        int van;

        /** Un bloque que vuelve a su color cuando ha pasado esa parte de los tres días. */
        private record Yema(double cuando, BlockPos donde, BlockState que) {
        }

        /** Día 1, la savia y la madera; día 2, las hojas; día 3, las flores. Siempre de abajo arriba. Las raíces beben por él. */
        private List<Yema> yemas() {
            Forma f = forma();
            RandomSource r = RandomSource.create(casa.asLong());
            Set<BlockPos> techo = new HashSet<>(f.techo);
            List<Yema> l = new ArrayList<>();
            for (var m : List.of(f.florido, f.flores)) for (var e : m.entrySet()) {
                BlockPos p = e.getKey();
                BlockState b = e.getValue();
                // el techo sigue abierto: por ahí entró la luz
                if (techo.contains(p)) continue;
                int dia = m == f.flores || b.is(Bosque.RACIMO.get()) || b.is(Bosque.HOJAS_BROTE.get()) ? 2 : b.getBlock() instanceof LeavesBlock || b.is(Blocks.CAVE_VINES_PLANT) || b.is(Blocks.MOSS_BLOCK) ? 1 : 0;
                double alto = Mth.clamp((p.getY() + BASE) / (double) Plano.ALTO, 0, 1);
                l.add(new Yema((dia + alto * 0.86 + r.nextDouble() * 0.12) / 3, p, b));
            }
            l.sort(java.util.Comparator.comparingDouble(Yema::cuando));
            return l;
        }

        /** De 0 a 1: cuenta también lo que se duerma y lo que pase lejos de aquí. */
        double brotado(ServerLevel n) {
            return muerto == null ? 0 : Mth.clamp(Math.max(n.getGameTime() - muerto[0], n.getDayTime() - muerto[1]) / (double) TRES_DIAS, 0, 1);
        }

        private void rebrotar(ServerLevel n) {
            if (muerto == null) {
                muerto = new long[]{n.getGameTime(), n.getDayTime()};
                de(n).setDirty();
            }
            if (van < 0 || n.getGameTime() % 5 != 0) return;
            if (yemas == null) yemas = yemas();
            double ya = brotado(n);
            int hechas = 0;
            // poco a poco si alguien mira; si se vuelve tras días fuera, se pone al día enseguida
            for (; van < yemas.size() && yemas.get(van).cuando <= ya && hechas < 700; van++) {
                Yema y = yemas.get(van);
                if (!poner(n, y.donde, y.que, false)) continue;
                hechas++;
                if (n.random.nextInt(12) == 0) chispa(n, y.que.is(Bosque.RACIMO.get()) || y.que.is(Bosque.PETALO_GIGANTE.get()) ? Beasts.PETALO.get() : Beasts.DESTELLO.get(), Vec3.atCenterOf(casa.offset(y.donde)));
            }
            if (hechas > 0) de(n).setDirty();
            if (van == yemas.size()) {
                van = -1;
                yemas = null;
                de(n).setDirty();
                sonar(n, centro().add(0, 8, 0), "bloom", 3, 0.8F);
                for (int i = 0; i < 160; i++) chispa(n, Beasts.PETALO.get(), centro().add((n.random.nextDouble() - 0.5) * 70, n.random.nextDouble() * 34 - 6, (n.random.nextDouble() - 0.5) * 70));
            }
        }

        private static void chispa(ServerLevel n, ParticleOptions que, Vec3 p) {
            for (ServerPlayer j : n.players()) n.sendParticles(j, que, true, p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0.01);
        }
    }

    // ---------- disco ----------

    private static Salon leer(CompoundTag tag, HolderLookup.Provider r) {
        Salon s = new Salon();
        var bloques = r.lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK);
        for (Tag t : tag.getList("Salones", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            Arena a = new Arena(BlockPos.of(c.getLong("Casa")));
            a.etapa = c.getInt("Etapa");
            ListTag paleta = c.getList("Paleta", Tag.TAG_COMPOUND);
            BlockState[] estados = new BlockState[paleta.size()];
            for (int i = 0; i < estados.length; i++) estados[i] = NbtUtils.readBlockState(bloques, paleta.getCompound(i));
            long[] donde = c.getLongArray("Donde");
            int[] que = c.getIntArray("Que");
            for (int i = 0; i < donde.length; i++) a.cambios.put(BlockPos.of(donde[i]), new Cambio(estados[que[i * 2]], estados[que[i * 2 + 1]]));
            for (long k : c.getLongArray("Crecidos")) a.crecidos.add(k);
            if (c.contains("Muerto")) a.muerto = c.getLongArray("Muerto");
            a.van = c.getInt("Van");
            a.camara = c.getBoolean("Camara");
            // si se cerró a medio abrir, se termina de abrir
            if (a.camara) a.abre = 60;
            s.arenas.put(a.casa, a);
        }
        for (Tag t : tag.getList("Deudas", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            ListTag paleta = c.getList("Paleta", Tag.TAG_COMPOUND);
            long[] donde = c.getLongArray("Donde");
            int[] que = c.getIntArray("Que");
            List<Deuda> l = new ArrayList<>();
            for (int i = 0; i < donde.length; i++) l.add(new Deuda(BlockPos.of(donde[i]), NbtUtils.readBlockState(bloques, paleta.getCompound(que[i * 2])), NbtUtils.readBlockState(bloques, paleta.getCompound(que[i * 2 + 1]))));
            s.deudas.put(c.getLong("Trozo"), l);
        }
        return s;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider r) {
        ListTag lista = new ListTag();
        for (Arena a : arenas.values()) {
            CompoundTag c = new CompoundTag();
            c.putLong("Casa", a.casa.asLong());
            c.putInt("Etapa", a.etapa);
            Map<BlockState, Integer> num = new HashMap<>();
            ListTag paleta = new ListTag();
            long[] donde = new long[a.cambios.size()];
            int[] que = new int[donde.length * 2];
            int i = 0;
            for (var e : a.cambios.entrySet()) {
                donde[i] = e.getKey().asLong();
                int k = 0;
                for (BlockState b : new BlockState[]{e.getValue().antes, e.getValue().puesto}) {
                    Integer m = num.get(b);
                    if (m == null) {
                        num.put(b, m = num.size());
                        paleta.add(NbtUtils.writeBlockState(b));
                    }
                    que[i * 2 + k++] = m;
                }
                i++;
            }
            c.put("Paleta", paleta);
            c.putLongArray("Donde", donde);
            c.putIntArray("Que", que);
            c.putLongArray("Crecidos", new ArrayList<>(a.crecidos));
            if (a.muerto != null) c.putLongArray("Muerto", a.muerto);
            c.putInt("Van", a.van);
            c.putBoolean("Camara", a.camara);
            lista.add(c);
        }
        tag.put("Salones", lista);
        ListTag debe = new ListTag();
        for (var e : deudas.entrySet()) {
            CompoundTag c = new CompoundTag();
            List<BlockState> paleta = new ArrayList<>();
            long[] donde = new long[e.getValue().size()];
            int[] que = new int[donde.length * 2];
            for (int i = 0; i < donde.length; i++) {
                Deuda d = e.getValue().get(i);
                donde[i] = d.donde.asLong();
                int k = 0;
                for (BlockState b : new BlockState[]{d.espera, d.que}) {
                    if (!paleta.contains(b)) paleta.add(b);
                    que[i * 2 + k++] = paleta.indexOf(b);
                }
            }
            ListTag nombres = new ListTag();
            for (BlockState b : paleta) nombres.add(NbtUtils.writeBlockState(b));
            c.putLong("Trozo", e.getKey());
            c.put("Paleta", nombres);
            c.putLongArray("Donde", donde);
            c.putIntArray("Que", que);
            debe.add(c);
        }
        tag.put("Deudas", debe);
        return tag;
    }
}
