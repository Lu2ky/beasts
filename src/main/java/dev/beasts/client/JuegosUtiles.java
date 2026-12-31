package dev.beasts.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import java.util.function.BiConsumer;

/**
 * Los minijuegos del hacha (4 cuña, 5 bisel, 6 asentado) y del pico (7 equilibrio, 8 dos puntas, 9 temple).
 * Las coordenadas del ratón y del dibujo son relativas al centro del tablero.
 */
final class JuegosUtiles {
    private static final int DURA = 160;
    private static final int CLARO = 0xFFFFFFFF, VERDE = 0xFF3FAF4A, HUECO = 0xFF55453A, SAVIA = 0xFF7FE8FF;
    final int cual;
    private final int dificultad;
    private final ItemStack util;
    private final RandomSource azar = RandomSource.create();
    private final BiConsumer<SoundEvent, Float> suena;
    /** -1 mientras se juega; al acabar, de 0 a 100. */
    int nota = -1;
    private int t, hechos, suma, dentro, destello;
    private double mx, my;
    private boolean pulsado;
    // cuña
    private float carga, cargaAntes, zona, hundida;
    // bisel
    private float brasa, brasaAntes;
    private final float[] filo = new float[26];
    // asentado
    private double angulo;
    private float ritmo, ritmoAntes;
    // equilibrio
    private float cae, caeAntes, empuje, viento;
    // dos puntas
    private final int[] cuando = new int[12];
    private final boolean[] derecha = new boolean[12], pasada = new boolean[12];
    private int luz, ladoLuz;
    // temple
    private float calor, calorAntes, meta;
    private int espera;

    JuegosUtiles(int cual, int dificultad, ItemStack util, BiConsumer<SoundEvent, Float> suena) {
        this.cual = cual;
        this.dificultad = dificultad;
        this.util = util;
        this.suena = suena;
        otraZona();
        meta = 0.4F + azar.nextFloat() * 0.45F;
        cae = azar.nextBoolean() ? 0.12F : -0.12F;
        int paso = 22;
        for (int i = 0; i < 12; i++) {
            cuando[i] = paso;
            derecha[i] = azar.nextBoolean();
            paso += 17 - dificultad + azar.nextInt(3) * 3;
        }
    }

    private void otraZona() {
        zona = 0.5F + azar.nextFloat() * 0.38F;
    }

    private float margen() {
        return (0.24F - 0.022F * dificultad) / 2;
    }

    private void acaba(int n) {
        if (nota < 0) nota = Mth.clamp(n, 0, 100);
    }

    /** Un golpe que vale más cuanto más centrado; a los cinco se acaba. */
    private void puntuar(float lejos, float ancho, int veces, SoundEvent bien) {
        boolean acierta = lejos <= ancho;
        if (acierta) suma += (int) (100 - 35 * lejos / ancho);
        suena.accept(acierta ? bien : SoundEvents.ITEM_BREAK, acierta ? 1.3F : 1.5F);
        destello = acierta ? 6 : -6;
        if (++hechos >= veces) acaba(suma / veces);
    }

    void raton(double x, double y) {
        mx = x;
        my = y;
    }

    void pulsa(int lado) {
        pulsado = true;
        if (cual == 8) {
            int mejor = -1;
            for (int i = 0; i < 12; i++) if (!pasada[i] && Math.abs(cuando[i] - t) <= 8) {
                mejor = i;
                break;
            }
            ladoLuz = lado;
            if (mejor < 0) {
                luz = -5;
                return;
            }
            pasada[mejor] = true;
            boolean bien = derecha[mejor] == lado > 0 && Math.abs(cuando[mejor] - t) <= 6 - dificultad / 3;
            if (bien) hechos++;
            luz = bien ? 7 : -7;
            suena.accept(bien ? SoundEvents.ANVIL_USE : SoundEvents.ITEM_BREAK, lado > 0 ? 1.9F : 1.6F);
        } else if (cual == 9 && espera == 0) {
            puntuar(Math.abs(calor - meta), margen() * 1.25F, 4, SoundEvents.FIRE_EXTINGUISH);
            espera = 16;
        }
    }

    void suelta() {
        if (pulsado && cual == 4 && carga > 0.08F) martillo();
        pulsado = false;
    }

    private void martillo() {
        float lejos = Math.abs(carga - zona);
        if (lejos <= margen()) hundida += 0.2F;
        puntuar(lejos, margen(), 5, SoundEvents.ANVIL_LAND);
        carga = 0;
        otraZona();
    }

    void tick() {
        if (nota >= 0) return;
        t++;
        cargaAntes = carga;
        brasaAntes = brasa;
        ritmoAntes = ritmo;
        caeAntes = cae;
        calorAntes = calor;
        if (destello != 0) destello -= Integer.signum(destello);
        if (luz != 0) luz -= Integer.signum(luz);
        switch (cual) {
            case 4 -> {
                if (pulsado) {
                    carga += 0.026F + 0.004F * dificultad;
                    if (carga >= 1) {
                        carga = 1;
                        martillo();
                        pulsado = false;
                    }
                }
            }
            case 5 -> {
                float r = t * (0.034F + 0.004F * dificultad);
                brasa = Mth.sin(r) * (0.72F + 0.28F * Mth.sin(r * 0.43F));
                if (Math.hypot(mx - filoX(brasa), my - filoY(brasa)) <= 13 - dificultad * 0.7) {
                    dentro++;
                    int i = Math.round((brasa + 1) / 2 * (filo.length - 1));
                    for (int k = -1; k <= 1; k++) if (i + k >= 0 && i + k < filo.length) filo[i + k] = Math.min(1, filo[i + k] + 0.12F);
                    if (t % 8 == 0) suena.accept(SoundEvents.GRINDSTONE_USE, 1.8F);
                }
                if (t >= DURA) acaba(dentro * 130 / DURA);
            }
            case 6 -> {
                double a = Math.atan2(my, mx), d = Math.hypot(mx, my), giro = Math.abs(Math.IEEEremainder(a - angulo, Math.PI * 2));
                angulo = a;
                ritmo = Mth.lerp(0.22F, ritmo, d > 8 && d < 58 ? (float) giro / 0.6F : 0);
                if (Math.abs(ritmo - 0.5F) <= margen() * 1.3F) {
                    dentro++;
                    if (t % 9 == 0) suena.accept(SoundEvents.GRINDSTONE_USE, 1.4F);
                }
                if (t >= DURA + 20) acaba(dentro * 130 / DURA);
            }
            case 7 -> {
                if (t % 24 == 1) viento = (azar.nextFloat() - 0.5F) * (0.006F + 0.0016F * dificultad);
                empuje = Mth.clamp(empuje * 0.94F + cae * (0.007F + 0.0008F * dificultad) + viento * 0.4F - (float) Mth.clamp(mx / 90, -1, 1) * -0.0085F, -0.07F, 0.07F);
                cae += empuje;
                if (Math.abs(cae) >= 1) {
                    cae = Mth.clamp(cae, -1, 1);
                    empuje *= -0.3F;
                }
                if (Math.abs(cae) <= margen() * 3.4F) dentro++;
                if (t >= DURA) acaba(dentro * 125 / DURA);
            }
            case 8 -> {
                for (int i = 0; i < 12; i++) if (!pasada[i] && t - cuando[i] > 8) pasada[i] = true;
                if (t > cuando[11] + 14) acaba(hechos * 100 / 12);
            }
            default -> {
                if (espera > 0) {
                    if (--espera == 0) {
                        calor = 0;
                        meta = 0.4F + azar.nextFloat() * 0.45F;
                    }
                    return;
                }
                // cada pieza coge calor a su manera
                calor += (0.0095F + 0.0016F * dificultad) * (0.75F + 0.5F * Mth.sin(hechos * 2.1F + 1));
                if (calor >= 1) {
                    calor = 1;
                    puntuar(1, 0.1F, 4, SoundEvents.FIRE_EXTINGUISH);
                    espera = 16;
                }
            }
        }
    }

    /** Solo en la prueba automática. */
    void solo(boolean fallar) {
        if (nota >= 0) return;
        if (fallar) {
            if (cual == 4 && !pulsado) pulsa(-1);
            return;
        }
        switch (cual) {
            case 4 -> {
                if (!pulsado) pulsa(-1);
                else if (carga >= zona - 0.02F) suelta();
            }
            case 5 -> raton(filoX(brasa), filoY(brasa));
            case 6 -> raton(Math.cos(t * 0.3) * 34, Math.sin(t * 0.3) * 34);
            case 7 -> raton(-(cae * 1.6 + empuje * 22) * 90, 0);
            case 8 -> {
                for (int i = 0; i < 12; i++) if (!pasada[i] && cuando[i] == t) pulsa(derecha[i] ? 1 : -1);
            }
            default -> {
                if (espera == 0 && Math.abs(calor - meta) < 0.02F) pulsa(-1);
            }
        }
    }

    // ---------- dibujo ----------

    private static float filoX(float s) {
        return -48 + 78 * Mth.cos(s * 0.72F);
    }

    private static float filoY(float s) {
        return 78 * Mth.sin(s * 0.72F) * 0.72F;
    }

    private static void punto(GuiGraphics g, double x, double y, int r, int color) {
        g.fill((int) x - r, (int) y - r + 1, (int) x + r, (int) y + r - 1, color);
        g.fill((int) x - r + 1, (int) y - r, (int) x + r - 1, (int) y + r, color);
    }

    private static int mezcla(int a, int b, float f) {
        int c = 0xFF;
        for (int s = 16; s >= 0; s -= 8) c = c << 8 | (int) Mth.lerp(f, a >> s & 255, b >> s & 255);
        return c;
    }

    /** El color del metal según el calor: gris, rojo oscuro, naranja, amarillo y blanco. */
    static int ascua(float f) {
        int[] c = {0x6A6E78, 0x7A2018, 0xD8481C, 0xF8A030, 0xFFE070, 0xFFFBE8};
        float p = Mth.clamp(f, 0, 0.999F) * 5;
        return mezcla(c[(int) p], c[(int) p + 1], p - (int) p);
    }

    void dibuja(GuiGraphics g, Font letra, float parcial) {
        int aviso = destello > 0 ? 0xFF7CFF7C : destello < 0 ? 0xFFFF6048 : 0;
        switch (cual) {
            case 4 -> {
                float c = Mth.lerp(parcial, cargaAntes, carga);
                // la cabeza del hacha, el mango y la cuña que se va hundiendo
                g.fill(-52, 6, -4, 34, 0xFF8E939E);
                g.fill(-52, 6, -4, 9, 0xFFC6CBD6);
                g.fill(-62, -2, -52, 42, 0xFFB4BAC6);
                g.fill(-65, 2, -62, 38, 0xFFF0F4FA);
                g.fill(-26, 4, -10, 48, 0xFF7A4E2A);
                g.fill(-22, 4, -20, 48, 0xFF8E6036);
                int cu = 4 - 20 + (int) (hundida * 20);
                g.fill(-21, cu, -15, 5, 0xFFD8A860);
                g.fill(-21, cu, -15, cu + 2, 0xFFF4D898);
                int mz = cu - 12 - (int) (c * 22);
                g.fill(-32, mz, -4, mz + 11, 0xFF4A4650);
                g.fill(-32, mz, -4, mz + 2, 0xFF7E7A88);
                g.fill(-4, mz + 4, 30, mz + 8, 0xFF7A4E2A);
                if (aviso != 0) for (int i = 0; i < 7; i++) punto(g, -18 + Math.cos(i) * (16 - Math.abs(destello)), cu + Math.sin(i * 2.4) * 9, 1, aviso);
                int a = -36, h = 84;
                g.fill(64, a, 80, a + h, HUECO);
                g.fill(64, a + (int) ((1 - zona - margen()) * h), 80, a + (int) ((1 - zona + margen()) * h), VERDE);
                int y = a + (int) ((1 - c) * h);
                g.fill(67, y, 77, a + h, 0xFFE09A40);
                g.fill(60, y - 1, 84, y + 1, CLARO);
                g.drawCenteredString(letra, hechos + " / 5", 72, 51, 0xB0A090);
            }
            case 5 -> {
                g.fill(-78, -10, -20, 10, 0xFF70747E);
                g.fill(-90, -16, -70, 16, 0xFF5A5E68);
                // la media luna: brilla donde ya está limada
                for (int i = 0; i < filo.length * 3; i++) {
                    float s = i / (filo.length * 3F - 1) * 2 - 1;
                    int x = (int) filoX(s), y = (int) filoY(s);
                    g.fill(-22 + (int) (Math.abs(s) * 14), y - 1, x, y + 2, 0xFF8E939E);
                }
                for (int i = 0; i < filo.length * 3; i++) {
                    float s = i / (filo.length * 3F - 1) * 2 - 1;
                    punto(g, filoX(s), filoY(s), 3, mezcla(0x5C4A40, 0xF4FAFF, filo[i / 3]));
                }
                float b = Mth.lerp(parcial, brasaAntes, brasa);
                punto(g, filoX(b), filoY(b), 6, 0x60FF7020);
                punto(g, filoX(b), filoY(b), 3, 0xFFFFD060);
                // la lima, en el ratón
                g.fill((int) mx - 2, (int) my - 2, (int) mx + 26, (int) my + 3, 0xFFC8CCD6);
                for (int i = 0; i < 9; i++) g.fill((int) mx + i * 3 - 1, (int) my - 2, (int) mx + i * 3, (int) my + 3, 0xFF7E828C);
                g.fill((int) mx + 26, (int) my - 3, (int) mx + 40, (int) my + 4, 0xFF7A4E2A);
                progreso(g, dentro * 130F / DURA / 100, t / (float) DURA);
            }
            case 6 -> {
                g.fill(-66, -38, 66, 46, 0xFF4C4048);
                g.fill(-62, -34, 62, 42, 0xFF6C5E68);
                // el agua que deja cada vuelta
                for (int i = 0; i < 44; i++) {
                    double a = angulo - i * 0.11;
                    punto(g, Math.cos(a) * 34, Math.sin(a) * 28 + 4, 3, mezcla(0x6C5E68, 0xA8E4FF, (1 - i / 44F) * Math.min(1, ritmo * 1.6F)));
                }
                var pose = g.pose();
                pose.pushPose();
                pose.translate(Math.cos(angulo) * 34, Math.sin(angulo) * 28 + 4, 100);
                pose.scale(1.8F, 1.8F, 1.8F);
                g.renderItem(util, -8, -8);
                pose.popPose();
                int a = -38, h = 84;
                g.fill(88, a, 100, a + h, HUECO);
                g.fill(88, a + (int) ((0.5F - margen() * 1.3F) * h), 100, a + (int) ((0.5F + margen() * 1.3F) * h), VERDE);
                int y = a + (int) ((1 - Mth.clamp(Mth.lerp(parcial, ritmoAntes, ritmo), 0, 1)) * h);
                g.fill(84, y - 1, 104, y + 2, CLARO);
                progreso(g, dentro * 130F / DURA / 100, t / (DURA + 20F));
            }
            case 7 -> {
                float c = Mth.lerp(parcial, caeAntes, cae);
                float z = margen() * 3.4F;
                // el arco de equilibrio y el pico apoyado en un dedo
                for (int i = -40; i <= 40; i++) {
                    float s = i / 40F;
                    punto(g, Mth.sin(s * 0.9F) * 88, 44 - Mth.cos(s * 0.9F) * 88, 2, Math.abs(s) <= z ? VERDE : HUECO);
                }
                punto(g, Mth.sin(c * 0.9F) * 88, 44 - Mth.cos(c * 0.9F) * 88, 4, CLARO);
                var pose = g.pose();
                pose.pushPose();
                pose.translate(0, 44, 100);
                pose.mulPose(com.mojang.math.Axis.ZP.rotation(c * 0.9F));
                pose.scale(4, 4, 4);
                pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-45));
                g.renderItem(util, -2, -14);
                pose.popPose();
                g.fill(-5, 44, 5, 58, 0xFFD8A882);
                g.fill(-5, 44, 5, 46, 0xFFF0C8A4);
                int e = (int) (Mth.clamp(mx / 90, -1, 1) * 40);
                g.fill(Math.min(0, e), 54, Math.max(0, e), 56, 0xFFE09A40);
                progreso(g, dentro * 125F / DURA / 100, t / (float) DURA);
            }
            case 8 -> {
                // la cabeza del pico, con una punta a cada lado
                for (int i = -20; i <= 20; i++) {
                    float s = i / 20F;
                    int gr = 8 - (int) (Math.abs(s) * 6), y = 20 + (int) (s * s * 18);
                    g.fill(i * 3 - 2, y - gr, i * 3 + 2, y + gr, 0xFF8E939E);
                    g.fill(i * 3 - 2, y - gr, i * 3 + 2, y - gr + 2, 0xFFC6CBD6);
                }
                g.fill(-8, 10, 8, 50, 0xFF7A4E2A);
                g.fill(-10, 10, 10, 30, 0xFF6A6E78);
                for (int l = -1; l <= 1; l += 2) {
                    int c = luz != 0 && ladoLuz == l ? luz > 0 ? 0xFF7CFF7C : 0xFFFF6048 : HUECO;
                    g.fill(l * 62 - 13, 26, l * 62 + 13, 28, c);
                    g.fill(l * 62 - 13, 46, l * 62 + 13, 48, c);
                    g.fill(l * 62 - 1, -40, l * 62 + 1, 26, 0x40FFFFFF);
                    g.drawCenteredString(letra, l < 0 ? "A" : "D", l * 86, 33, 0xB0A090);
                }
                for (int i = 0; i < 12; i++) {
                    float falta = cuando[i] - t - parcial;
                    if (pasada[i] || falta > 32) continue;
                    double x = (derecha[i] ? 62 : -62), y = 37 - falta * 2.4;
                    if (y > 54) continue;
                    punto(g, x, y - 7, 2, 0x80FF7020);
                    punto(g, x, y, 5, 0xFFFF8030);
                    punto(g, x, y, 3, 0xFFFFE070);
                }
                g.drawCenteredString(letra, hechos + " / 12", 0, 51, 0xB0A090);
            }
            default -> {
                float c = Mth.lerp(parcial, calorAntes, calor);
                boolean moja = espera > 0;
                int baja = moja ? 24 : 0;
                g.fill(-74, 28, 34, 48, 0xFF6A4A2C);
                g.fill(-70, 24, 30, 30, 0xFF3C7EC8);
                for (int i = -20; i <= 20; i++) {
                    float s = i / 20F;
                    int gr = 7 - (int) (Math.abs(s) * 5), y = -16 + baja + (int) (s * s * 18), x = -20 + i * 2;
                    // la punta se calienta antes que el centro
                    int col = moja && y > 12 ? 0xFF5C6A78 : ascua(c * (0.45F + 0.55F * Math.abs(s)));
                    g.fill(x - 1, y - gr, x + 2, y + gr, col);
                }
                if (moja) for (int i = 0; i < 10; i++) punto(g, -62 + i * 9 + Math.sin(i * 3 + espera) * 3, 20 - (16 - espera) * (1.2 + i % 3), 2 + i % 2, 0x90FFFFFF);
                g.fill(60, -30, 104, 14, 0xFF2A1E14);
                g.fill(63, -27, 101, 11, ascua(meta));
                g.drawCenteredString(letra, Component.translatable("afilado.beasts.muestra"), 82, 18, 0xB0A090);
                if (aviso != 0) g.fill(60, 30, 104, 34, aviso);
                g.drawCenteredString(letra, hechos + " / 4", 82, 40, 0xB0A090);
            }
        }
    }

    /** A la izquierda, lo conseguido; a la derecha, el tiempo que queda. */
    private void progreso(GuiGraphics g, float bien, float tiempo) {
        int a = -38, h = 92;
        g.fill(-120, a, -113, a + h, HUECO);
        g.fill(-120, a + h - (int) (h * Math.min(1, bien)), -113, a + h, SAVIA);
        g.fill(113, a, 120, a + h, HUECO);
        g.fill(113, a + (int) (h * Math.min(1, tiempo)), 120, a + h, 0xFFC08040);
    }
}
