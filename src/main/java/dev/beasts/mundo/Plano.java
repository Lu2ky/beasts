package dev.beasts.mundo;

import dev.beasts.Beasts;
import dev.beasts.entity.BestiaEntity;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Supplier;

/**
 * El Árbol del Rey Ogro, bloque a bloque. Es siempre el mismo, así que se calcula una sola vez.
 * Coordenadas con el tronco en x = z = 0 e y = 0 en el bloque de suelo; null significa "no tocar".
 */
public final class Plano {
    public static final int R = 45, BAJO = 3, ALTO = 78;
    /** Altura del suelo del salón. */
    public static final int SALON = 44;
    private static final int RS = 23;
    private static final double INICIO = Math.toRadians(60);

    public record Vecino(double x, int y, double z, Supplier<? extends EntityType<? extends BestiaEntity>> tipo) {
    }

    public record Cofre(int x, int y, int z, boolean real) {
    }

    private static Plano unico;

    private final BlockState[] bloques = new BlockState[(2 * R + 1) * (2 * R + 1) * (BAJO + ALTO + 1)];
    public final List<Vecino> vecinos = new ArrayList<>();
    public final List<Cofre> cofres = new ArrayList<>();
    private final Random azar = new Random(7);
    private double anguloPuerta;

    public static synchronized Plano obtener() {
        if (unico == null) unico = new Plano();
        return unico;
    }

    /** La hoguera de la aldea, desde el pie del árbol. */
    public static net.minecraft.core.BlockPos hoguera() {
        return new net.minecraft.core.BlockPos(r(Math.cos(INICIO) * 31), 1, r(Math.sin(INICIO) * 31));
    }

    /** Dirección, en radianes, de la puerta del salón. */
    public double puerta() {
        return anguloPuerta;
    }

    private static int indice(int x, int y, int z) {
        return ((y + BAJO) * (2 * R + 1) + z + R) * (2 * R + 1) + x + R;
    }

    public BlockState en(int x, int y, int z) {
        return Math.abs(x) > R || Math.abs(z) > R || y < -BAJO || y > ALTO ? null : bloques[indice(x, y, z)];
    }

    private void pon(int x, int y, int z, BlockState b) {
        if (Math.abs(x) <= R && Math.abs(z) <= R && y >= -BAJO && y <= ALTO) bloques[indice(x, y, z)] = b;
    }

    private void pon(int x, int y, int z, Block b) {
        pon(x, y, z, b.defaultBlockState());
    }

    private static int r(double v) {
        return (int) Math.round(v);
    }

    private interface Pintor {
        void en(int x, int z, double d);
    }

    private static void disco(double cx, double cz, double radio, Pintor p) {
        for (int x = (int) Math.floor(cx - radio); x <= Math.ceil(cx + radio); x++) {
            for (int z = (int) Math.floor(cz - radio); z <= Math.ceil(cz + radio); z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (d <= radio) p.en(x, z, d);
            }
        }
    }

    private Plano() {
        terreno();
        copa();
        tronco();
        aldea();
        subida();
        salon();
        unirVallas();
        iluminar();
    }

    // ---------- suelo y raíces ----------

    private void terreno() {
        disco(0, 0, 44, (x, z, d) -> {
            boolean borde = d > 40 && azar.nextInt(3) != 0;
            for (int y = 1; y <= 12; y++) pon(x, y, z, Blocks.AIR);
            for (int y = -BAJO; y < 0; y++) pon(x, y, z, Blocks.DIRT);
            int a = azar.nextInt(10);
            pon(x, 0, z, borde || a < 2 ? Blocks.GRASS_BLOCK : a < 4 ? Blocks.PODZOL : a < 5 ? Blocks.COARSE_DIRT : a < 9 ? Bosque.MUSGO.get() : Blocks.ROOTED_DIRT);
            if (d > 20 && azar.nextInt(16) == 0 && a < 6) pon(x, 1, z, azar.nextInt(3) == 0 ? Blocks.BROWN_MUSHROOM : Blocks.FERN);
        });
    }

    private static double radioTronco(double y, double g) {
        double ancho = 8.5 + 5.5 * Math.exp(-Math.max(0, y) / 5.0);
        if (y > 34) ancho += 9 * Math.pow((y - 34) / 9, 2);
        return ancho + 0.7 * Math.sin(g * 7 + y * 0.12) + 0.4 * Math.sin(g * 13 - y * 0.2);
    }

    private BlockState corteza(int x, int y, int z) {
        double g = Math.atan2(z, x);
        double veta = Math.sin(g * 7 + y * 0.12);
        // savia luminosa que sube en espiral por las grietas
        if (veta < -0.93 && Math.sin(y * 0.7 + g * 3) > 0.2) return Bosque.SAVIA.get().defaultBlockState();
        if (azar.nextInt(26) == 0) return Bosque.MUSGO.get().defaultBlockState();
        return (veta > -0.8 ? Bosque.LENO.get() : Bosque.LENO_PELADO.get()).defaultBlockState();
    }

    private void tronco() {
        for (int y = -BAJO; y < SALON; y++) {
            int yy = y;
            disco(0, 0, 21, (x, z, d) -> {
                if (d <= radioTronco(yy, Math.atan2(z, x))) pon(x, yy, z, corteza(x, yy, z));
            });
        }
        for (int i = 0; i < 9; i++) {
            double g = i * Math.PI * 2 / 9 + 0.25;
            if (Math.abs(Math.IEEEremainder(g - INICIO, Math.PI * 2)) < 0.4) continue;
            double largo = 19 + azar.nextInt(5), curva = (azar.nextDouble() - 0.5) * 0.5;
            for (double s = 9; s < largo; s += 0.4) {
                double t = (s - 9) / (largo - 9), a = g + curva * t * t;
                int alto = r(8 * Math.pow(1 - t, 1.7));
                disco(Math.cos(a) * s, Math.sin(a) * s, 2.2 - 1.3 * t, (x, z, d) -> {
                    for (int y = 0; y <= alto; y++) pon(x, y, z, corteza(x, y, z));
                });
            }
        }
    }

    // ---------- copa ----------

    private void copa() {
        List<double[]> nubes = new ArrayList<>();
        for (int i = 0; i < 13; i++) {
            double g = i * Math.PI * 2 / 13 + azar.nextDouble() * 0.2;
            double radio = 9 + azar.nextDouble() * 3, lejos = 43 - radio - azar.nextDouble() * 4;
            nubes.add(new double[]{Math.cos(g) * lejos, SALON + 5 + azar.nextDouble() * 12, Math.sin(g) * lejos, radio});
        }
        for (int i = 0; i < 9; i++) {
            double g = i * Math.PI * 2 / 9, lejos = 13 + azar.nextDouble() * 5;
            nubes.add(new double[]{Math.cos(g) * lejos, SALON + 20 + azar.nextDouble() * 4, Math.sin(g) * lejos, 11});
        }
        nubes.add(new double[]{0, SALON + 24, 0, 12});
        for (double[] n : nubes) {
            for (int x = r(n[0] - n[3]); x <= n[0] + n[3]; x++)
                for (int z = r(n[2] - n[3]); z <= n[2] + n[3]; z++)
                    for (int y = r(n[1] - n[3] * 0.65); y <= n[1] + n[3] * 0.65; y++) {
                        double d = Math.sqrt(Math.pow(x - n[0], 2) + Math.pow((y - n[1]) / 0.65, 2) + Math.pow(z - n[2], 2));
                        if (d > n[3] - azar.nextDouble() * 1.2 || d < n[3] - 4) continue;
                        pon(x, y, z, hoja());
                    }
            // rama que une cada nube con el tronco
            double h = Math.hypot(n[0], n[2]);
            for (double s = 0; s < h; s += 0.5) {
                double t = s / h, y = SALON - 6 + (n[1] - SALON + 6) * t * t;
                int gordo = t < 0.6 ? 1 : 0;
                for (int a = -gordo; a <= gordo; a++) for (int b = -gordo; b <= gordo; b++) pon(r(n[0] * t) + a, r(y) + b, r(n[2] * t), Bosque.LENO.get());
            }
        }
        // lianas con bayas luminosas colgando por debajo
        for (int i = 0; i < 260; i++) {
            double g = azar.nextDouble() * Math.PI * 2, d = 24 + azar.nextDouble() * 18;
            int x = r(Math.cos(g) * d), z = r(Math.sin(g) * d);
            for (int y = SALON - 8; y < SALON + 14; y++) {
                BlockState b = en(x, y, z);
                if (b == null) continue;
                if (!(b.getBlock() instanceof LeavesBlock)) break;
                int largo = 2 + azar.nextInt(8);
                for (int k = 1; k <= largo; k++) {
                    pon(x, y - k, z, Bosque.LIANA.get().defaultBlockState().setValue(Bosque.Liana.PUNTA, k == largo));
                }
                break;
            }
        }
    }

    private BlockState hoja() {
        Block b = azar.nextInt(9) == 0 ? Bosque.HOJAS_FLOR.get() : Bosque.HOJAS.get();
        return b.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true).setValue(LeavesBlock.DISTANCE, 7);
    }

    // ---------- aldea ----------

    private void aldea() {
        for (int i = 0; i < 6; i++) {
            double g = INICIO + Math.toRadians(45) + i * Math.toRadians(54);
            int cx = r(Math.cos(g) * 33), cz = r(Math.sin(g) * 33);
            choza(cx, 0, cz, 6, g + Math.PI, true);
            double ax = Math.cos(g) * 24, az = Math.sin(g) * 24;
            if (i % 2 == 0) {
                vecinos.add(new Vecino(ax, 1, az, Beasts.CAZADOR));
                vecinos.add(new Vecino(ax + 2, 1, az + 2, Beasts.CRIA));
            } else {
                vecinos.add(new Vecino(ax, 1, az, Beasts.JABALI));
                vecinos.add(new Vecino(cx, 1, cz, Beasts.CAZADOR));
            }
            cofres.add(new Cofre(cx + r(Math.cos(g) * 4), 1, cz + r(Math.sin(g) * 4), false));
            // sendero hasta la hoguera
            for (double t = 0; t <= 1; t += 0.03) {
                double a = g + (INICIO - g) * 0, d = 20 + 8 * t;
                disco(Math.cos(a) * d, Math.sin(a) * d, 1.5, (x, z, q) -> camino(x, z));
            }
        }
        for (double a = 0; a < Math.PI * 2; a += 0.03) disco(Math.cos(a) * 23, Math.sin(a) * 23, 1.6, (x, z, q) -> camino(x, z));
        // plaza: hoguera grande y tótem, delante de la subida
        double hx = Math.cos(INICIO) * 31, hz = Math.sin(INICIO) * 31;
        disco(hx, hz, 7, (x, z, d) -> {
            for (int y = 1; y < 9; y++) pon(x, y, z, Blocks.AIR);
            pon(x, 0, z, d < 3.6 ? (azar.nextInt(4) == 0 ? Blocks.MAGMA_BLOCK : Blocks.COBBLED_DEEPSLATE) : azar.nextBoolean() ? Blocks.MOSSY_COBBLESTONE : Blocks.GRAVEL);
            if (d < 1.8) pon(x, 1, z, Blocks.CAMPFIRE);
            else if (d < 3.6 && d > 2.6) pon(x, 1, z, Blocks.MOSSY_COBBLESTONE_SLAB);
        });
        totem(r(Math.cos(INICIO) * 40), r(Math.sin(INICIO) * 40));
        vecinos.add(new Vecino(Math.cos(INICIO + 0.16) * 31, 1, Math.sin(INICIO + 0.16) * 31, Beasts.BRUJO));
        vecinos.add(new Vecino(Math.cos(INICIO - 0.17) * 31, 1, Math.sin(INICIO - 0.17) * 31, Beasts.CRIA));
        // estacas alrededor de la aldea, con huecos
        for (int i = 0; i < 120; i++) {
            double g = i * Math.PI / 60;
            if (i % 10 < 2) continue;
            int x = r(Math.cos(g) * 42.5), z = r(Math.sin(g) * 42.5), alto = 2 + azar.nextInt(3);
            for (int y = 1; y <= alto; y++) pon(x, y, z, Bosque.TRONCO_PELADO.get());
            pon(x, alto + 1, z, i % 10 == 2 || i % 10 == 9 ? Blocks.LANTERN : Blocks.POINTED_DRIPSTONE);
        }
    }

    private void camino(int x, int z) {
        BlockState b = en(x, 0, z);
        if (b == null || !b.is(net.minecraft.tags.BlockTags.DIRT)) return;
        if (en(x, 1, z).isAir() || !en(x, 1, z).isSolid()) {
            pon(x, 0, z, azar.nextInt(4) == 0 ? Blocks.GRAVEL : Blocks.PACKED_MUD);
            pon(x, 1, z, Blocks.AIR);
        }
    }

    /** Choza redonda a medida de ogro, con la puerta mirando hacia ese ángulo. */
    private void choza(int cx, int y0, int cz, int radio, double puerta, boolean muros) {
        double px = Math.cos(puerta), pz = Math.sin(puerta);
        disco(cx, cz, radio, (x, z, d) -> {
            pon(x, y0, z, azar.nextInt(3) == 0 ? Blocks.COARSE_DIRT : Blocks.SPRUCE_PLANKS);
            boolean muro = d > radio - 1;
            double delante = (x - cx) * px + (z - cz) * pz, lado = Math.abs((x - cx) * -pz + (z - cz) * px);
            for (int y = 1; y <= 5; y++) {
                Block b = Blocks.AIR;
                boolean poste = Math.floorMod(x * 3 + z * 5, 7) == 0;
                if (muro && !(delante > 0 && lado < 2.2 && y < 5)) {
                    if (muros) b = poste ? Bosque.TRONCO_PELADO.get() : y <= 2 ? (azar.nextBoolean() ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE) : Blocks.PACKED_MUD;
                    else if (poste) b = Bosque.TRONCO_PELADO.get();
                    else if (y == 1) b = Bosque.VALLA.get();
                }
                pon(x, y0 + y, z, b);
            }
        });
        for (int k = 0; k <= radio + 1; k++) {
            int kk = k;
            disco(cx, cz, radio + 1.3 - k, (x, z, d) -> {
                if (d > radio - 0.4 - kk) pon(x, y0 + 5 + kk, z, azar.nextInt(4) == 0 ? Bosque.MUSGO.get() : azar.nextInt(3) == 0 ? Blocks.DARK_OAK_PLANKS : Blocks.SPRUCE_PLANKS);
                else pon(x, y0 + 5 + kk, z, Blocks.AIR);
            });
        }
        for (int y = 0; y < 2; y++) pon(cx, y0 + 4 + radio + y, cz, Blocks.CHAIN);
        pon(cx, y0 + 3 + radio, cz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    private void totem(int x, int z) {
        for (int y = 1; y <= 11; y++) for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
            pon(x + a, y, z + b, y % 4 == 0 ? Blocks.BONE_BLOCK : a != 0 && b != 0 ? Bosque.TRONCO_PELADO.get() : Bosque.TRONCO.get());
        }
        for (int y : new int[]{2, 6, 10}) {
            // ojos y colmillos mirando a la hoguera
            pon(x - 1, y + 1, z - 1, Bosque.SAVIA.get());
            pon(x + 1, y + 1, z - 1, Bosque.SAVIA.get());
            pon(x, y, z - 2, Blocks.BONE_BLOCK);
        }
        for (int s = -1; s <= 1; s += 2) for (int k = 2; k <= 4; k++) pon(x + s * k, 9 + k / 2, z, Blocks.BONE_BLOCK);
        pon(x, 12, z, Blocks.GOLD_BLOCK);
        pon(x, 13, z, Blocks.SOUL_LANTERN);
    }

    // ---------- subida ----------

    private void subida() {
        double paso = 0.12, g = INICIO, h = 0;
        List<double[]> puntos = new ArrayList<>();
        double radio = 15.5;
        while (h < SALON) {
            // pegada al tronco hasta la mitad; luego se abre como una rama para entrar al salón por fuera
            double quiere = h < 24 ? Math.max(12.5, 15.5 - h * 0.4) : h < 36 ? 12.5 + 14.5 * (h - 24) / 12 : 27;
            double dr = quiere - radio;
            radio = quiere;
            g += Math.sqrt(Math.max(paso * paso * 0.25, paso * paso - dr * dr)) / radio;
            h += paso / 2.2;
            puntos.add(new double[]{g, radio, Math.min(SALON, h)});
        }
        anguloPuerta = g;
        for (double meta : new double[]{12, 24}) {
            double[] p = puntos.stream().filter(q -> q[2] >= meta).findFirst().orElseThrow();
            boolean guardia = meta == 24;
            int cx = r(Math.cos(p[0]) * 20), cz = r(Math.sin(p[0]) * 20), y = (int) meta;
            disco(cx, cz, 7.5, (x, z, d) -> {
                pon(x, y, z, d > 6.6 ? Bosque.TRONCO_PELADO.get() : Bosque.TABLONES.get());
                if (d < 6) pon(x, y - 1, z, Bosque.LENO.get());
                for (int k = 1; k < 8; k++) pon(x, y + k, z, d > 6.6 && k == 1 ? Bosque.VALLA.get() : Blocks.AIR);
            });
            for (double s = 8; s < 19; s += 0.5) {
                double q = s;
                disco(Math.cos(p[0]) * s, Math.sin(p[0]) * s, 1.4, (x, z, d) -> pon(x, r(y - 2 - (19 - q) * 0.5), z, Bosque.LENO.get()));
            }
            choza(r(Math.cos(p[0]) * 23), y, r(Math.sin(p[0]) * 23), 4, p[0] + Math.PI, false);
            cofres.add(new Cofre(r(Math.cos(p[0]) * 25), y + 1, r(Math.sin(p[0]) * 25), false));
            for (int s = -1; s <= 1; s += 2) {
                double a = p[0] + s * 0.16;
                vecinos.add(new Vecino(Math.cos(a) * 18, y + 1, Math.sin(a) * 18, guardia ? Beasts.GUARDIA : s < 0 ? Beasts.CAZADOR : Beasts.BRUJO));
            }
        }
        // llegada: un balcón delante de la puerta
        double bx = Math.cos(g) * 28, bz = Math.sin(g) * 28;
        disco(bx, bz, 5.5, (x, z, d) -> {
            pon(x, SALON, z, d > 4.6 ? Bosque.LENO_PELADO.get() : Bosque.LENO.get());
            pon(x, SALON - 1, z, Bosque.LENO.get());
            for (int k = 1; k < 9; k++) pon(x, SALON + k, z, d > 4.6 && k == 1 ? Bosque.VALLA.get() : Blocks.AIR);
        });
        Map<Long, Double> puesto = new HashMap<>();
        for (int n = 0; n < puntos.size(); n++) {
            double[] p = puntos.get(n);
            for (double w = -2; w <= 2; w += 0.25) {
                int x = r(Math.cos(p[0]) * (p[1] + w)), z = r(Math.sin(p[0]) * (p[1] + w));
                long clave = (long) x << 32 ^ (z & 0xffffffffL);
                Double antes = puesto.get(clave);
                if (antes != null && p[2] - antes < 5) continue;
                puesto.put(clave, p[2]);
                int medios = r(p[2] * 2);
                int y = medios / 2;
                boolean media = medios % 2 == 1;
                for (int k = 1; k <= 6; k++) pon(x, y + k, z, Blocks.AIR);
                pon(x, y, z, azar.nextInt(4) == 0 ? Bosque.LENO.get() : Bosque.TABLONES.get());
                pon(x, y - 1, z, Bosque.LENO.get());
                if (media) pon(x, y + 1, z, Bosque.LOSA.get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
                // bordillo con farol cada pocos pasos
                if (w >= 1.75 && n % 90 < 8 && p[2] > 2 && p[2] < SALON - 2) {
                    pon(x, y + 1, z, Bosque.TRONCO_PELADO.get());
                    pon(x, y + 2, z, Blocks.LANTERN);
                }
            }
        }
    }

    // ---------- salón del rey ----------

    private void salon() {
        double px = Math.cos(anguloPuerta), pz = Math.sin(anguloPuerta);
        disco(0, 0, RS + 1.5, (x, z, d) -> {
            double g = Math.atan2(z, x);
            double delante = x * px + z * pz, lado = Math.abs(-x * pz + z * px);
            boolean puerta = delante > 0 && lado < 2.6;
            for (int y = -2; y < 0; y++) if (d < RS + y * 1.5) pon(x, SALON + y, z, Bosque.LENO.get());
            // suelo: anillos de madera, un sol de savia y musgo
            Block s = d > 21.5 ? Bosque.LENO.get() : Math.abs(d - 17) < 0.6 || Math.abs(d - 8) < 0.6 ? Bosque.LENO_PELADO.get()
                    : d < 17 && d > 8 && Math.abs(Math.sin(g * 4)) < 0.6 / d * 4 ? (r(d) % 3 == 0 ? Bosque.SAVIA.get() : Bosque.MUSGO.get())
                    : d < 2 ? Bosque.SAVIA.get() : r(d) == 12 ? Bosque.RUNICO.get() : r(d) % 2 == 0 ? Bosque.LENO.get() : Bosque.TABLONES.get();
            if (d <= RS + 0.7 || !puerta) pon(x, SALON, z, s);
            double techo = 11 + 7 * Math.sqrt(Math.max(0, 1 - Math.pow(d / (RS + 1.5), 2)));
            boolean muro = d > RS - 0.6;
            boolean costilla = Math.abs(Math.sin(g * 6)) < 0.09;
            for (int y = 1; y <= 19; y++) {
                if (y > techo + 1) break;
                BlockState b = Blocks.AIR.defaultBlockState();
                if (y > techo - 1) b = costilla || d < 2 ? Bosque.LENO.get().defaultBlockState() : hoja();
                else if (muro) {
                    boolean ventana = y >= 5 && y <= 9 && Math.abs(Math.sin(g * 6)) > 0.75;
                    b = puerta && y <= 8 ? b : costilla || y <= 1 || y == 11 ? Bosque.LENO.get().defaultBlockState() : ventana ? b
                            : y <= 3 ? Bosque.LENO_PELADO.get().defaultBlockState() : hoja();
                }
                pon(x, SALON + y, z, b);
            }
        });
        // seis columnas: sirven para cubrirse del rayo del hada
        for (int i = 0; i < 6; i++) {
            double g = anguloPuerta + Math.PI / 6 + i * Math.PI / 3;
            int cx = r(Math.cos(g) * 17), cz = r(Math.sin(g) * 17);
            for (int y = 1; y <= 16; y++) {
                int yy = y;
                disco(cx, cz, y <= 2 || y >= 12 ? 1.9 : 1.2, (x, z, d) -> {
                    if (en(x, SALON + yy, z) != null && en(x, SALON + yy, z).isAir()) pon(x, SALON + yy, z, yy == 6 ? Bosque.SAVIA.get().defaultBlockState() : corteza(x, yy, z));
                });
            }
        }
        // faroles y flores colgando del techo
        for (int i = 0; i < 12; i++) {
            double g = i * Math.PI / 6, d = i % 2 == 0 ? 11 : 6;
            colgar(r(Math.cos(g) * d), r(Math.sin(g) * d), i % 2 == 0);
        }
        // trono al fondo, frente a la puerta
        for (int a = -3; a <= 3; a++) for (int fondo = 0; fondo <= 3; fondo++) for (int y = 1; y <= 8; y++) {
            int x = r(-px * (18 + fondo * 0.9) - pz * a), z = r(-pz * (18 + fondo * 0.9) + px * a);
            boolean brazo = Math.abs(a) == 3, respaldo = fondo == 3;
            if (y <= 2 || brazo && y <= 4 || respaldo && y <= 8 - Math.abs(a) / 2) {
                pon(x, SALON + y, z, respaldo && y == 8 - Math.abs(a) / 2 || brazo && y == 4 ? Blocks.GOLD_BLOCK : y == 2 && !brazo && !respaldo ? Bosque.MUSGO.get() : Bosque.LENO_PELADO.get());
            }
        }
        for (int s = -1; s <= 1; s += 2) {
            double g = anguloPuerta + Math.PI + s * 0.32;
            cofres.add(new Cofre(r(Math.cos(g) * 20), SALON + 1, r(Math.sin(g) * 20), true));
        }
        vecinos.add(new Vecino(0.5, SALON + 1, 0.5, Beasts.OGRO));
    }

    private void colgar(int x, int z, boolean farol) {
        for (int y = 20; y > 3; y--) {
            BlockState b = en(x, SALON + y, z);
            if (b == null || !b.isAir() || en(x, SALON + y + 1, z) == null || en(x, SALON + y + 1, z).isAir()) continue;
            if (!farol) {
                pon(x, SALON + y + 1, z, Bosque.LENO.get());
                pon(x, SALON + y, z, Blocks.SPORE_BLOSSOM);
                return;
            }
            for (int k = 0; k < 4; k++) pon(x, SALON + y - k, z, Blocks.CHAIN);
            pon(x, SALON + y - 4, z, Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
            return;
        }
    }

    // Luz ambiental invisible: que se vea lo que ataca y que no aparezcan otros monstruos.
    private void iluminar() {
        for (int x = -40; x <= 40; x += 5) for (int z = -40; z <= 40; z += 5) {
            double d = Math.hypot(x, z);
            if (d < 21) for (int y : new int[]{4, 10}) luz(x, SALON + y, z, 15);
            if (d > 14 && d < 42) luz(x, 5, z, 12);
        }
    }

    private void luz(int x, int y, int z, int nivel) {
        BlockState b = en(x, y, z);
        if (b != null && b.isAir()) pon(x, y, z, Blocks.LIGHT.defaultBlockState().setValue(net.minecraft.world.level.block.LightBlock.LEVEL, nivel));
    }

    private void unirVallas() {
        for (int y = 0; y <= ALTO; y++) for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            BlockState b = en(x, y, z);
            if (b == null || !(b.getBlock() instanceof FenceBlock)) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockState v = en(x + d.getStepX(), y, z + d.getStepZ());
                boolean une = v != null && (v.getBlock() instanceof FenceBlock || v.is(net.minecraft.tags.BlockTags.LOGS) || v.is(net.minecraft.tags.BlockTags.PLANKS));
                b = b.setValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(d), une);
            }
            pon(x, y, z, b);
        }
    }
}
