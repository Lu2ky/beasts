package dev.beasts.client;

import dev.beasts.entity.Personaje;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.cache.object.GeoBone;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Lo que hace que un personaje no parezca un muñeco: cada hueso persigue su pose con un muelle propio, así el cuerpo empieza,
 * el brazo le sigue y la mano llega tarde y se pasa un poco. Encima van la mirada, la voz, el vuelo y las alas, que se calculan
 * en cada fotograma y por eso no van a saltos.
 */
final class Vivo {
    /** Hueso, veces por segundo que oscilaría su muelle y cuánto se frena (1 no se pasa nunca). */
    private record Muelle(String hueso, float hz, float freno) {
    }

    private static final Muelle[] MUELLES = {new Muelle("cuerpo", 1.7F, 0.68F), new Muelle("cabeza", 2.1F, 0.62F), new Muelle("brazo_d", 2.0F, 0.56F), new Muelle("brazo_i", 1.8F, 0.56F),
            new Muelle("antebrazo_d", 2.3F, 0.48F), new Muelle("antebrazo_i", 2.1F, 0.48F), new Muelle("garra_d", 2.5F, 0.42F), new Muelle("garra_i", 2.4F, 0.42F),
            new Muelle("pierna_d", 1.3F, 0.45F), new Muelle("pierna_i", 1.15F, 0.45F), new Muelle("pantorrilla_d", 1.4F, 0.38F), new Muelle("pantorrilla_i", 1.25F, 0.38F), new Muelle("pie_d", 1.6F, 0.36F), new Muelle("pie_i", 1.5F, 0.36F)};
    /** Lo que cuelga: hueso, ritmo, freno y cuánto lo arrastran el cuerpo y el vuelo. */
    private record Cuelga(String hueso, float hz, float freno, float tira) {
    }

    private static final Cuelga[] CUELGAN = {new Cuelga("mechon_d", 1.5F, 0.24F, 0.8F), new Cuelga("mechon_i", 1.65F, 0.24F, 0.8F), new Cuelga("nuca", 1.35F, 0.26F, 0.7F), new Cuelga("rizo", 1.7F, 0.2F, -0.8F), new Cuelga("rizo2", 2.1F, 0.17F, -1.1F),
            new Cuelga("falda_f", 1.3F, 0.32F, 0.4F), new Cuelga("falda_t", 1.2F, 0.3F, 0.7F), new Cuelga("cola", 0.95F, 0.26F, 1), new Cuelga("cola2", 0.85F, 0.22F, 1.3F), new Cuelga("zurron", 1.2F, 0.25F, 0.6F), new Cuelga("melena", 1, 0.3F, 0.6F)};

    /** Por hueso: ángulos (3) y velocidades (3), en radianes. */
    private final Map<String, float[]> estado = new HashMap<>();
    private float antes = -1, voz, aleteo, brio, caeAntes, ladeaAntes, yawAntes;

    void mueve(Personaje p, float parcial, Function<String, GeoBone> huesos) {
        float ahora = p.tickCount + parcial, dt = antes < 0 ? 0 : (ahora - antes) / 20;
        // la misma imagen se dibuja varias veces (las sombras): el tiempo solo pasa una
        if (dt < 0 || dt > 0.4F) {
            estado.clear();
            dt = 0;
        }
        antes = ahora;
        float t = ahora / 20, labio = Mth.lerp(parcial, p.labioAntes, p.labio), cae = Mth.lerp(parcial, p.caeAntes, p.cae), ladea = Mth.lerp(parcial, p.ladeaAntes, p.ladea), yaw = Mth.rotLerp(parcial, p.yRotO, p.getYRot());
        voz += (labio - voz) * (1 - (float) Math.exp(-dt * 7));
        brio += (p.brio - brio) * (1 - (float) Math.exp(-dt * 5));

        // la voz le sale del cuerpo: el pecho sube y la cabeza acentúa
        suma(huesos, "cuerpo", -4.5F * voz, 0, 0);
        suma(huesos, "cabeza", -6 * voz + 5 * labio * Mth.sin(t * 9.1F) * 0.4F, 3 * voz * Mth.sin(t * 3.7F), 4 * voz * Mth.sin(t * 2.9F + 1));
        for (int l = -1; l <= 1; l += 2) {
            String s = l > 0 ? "_d" : "_i";
            suma(huesos, "brazo" + s, -7 * voz, 0, l * 5 * voz);
            suma(huesos, "garra" + s, 14 * voz, 0, 0);
            // las piernas se quedan atrás cuando arranca
            suma(huesos, "pierna" + s, cae * (l > 0 ? 0.55F : 0.75F), 0, -ladea * 0.35F);
            suma(huesos, "pantorrilla" + s, Math.max(0, cae) * 0.35F, 0, 0);
        }
        if (p.mira != null) mirar(p, parcial, yaw, cae, huesos);

        for (Muelle m : MUELLES) {
            GeoBone b = huesos.apply(m.hueso);
            if (b == null) continue;
            float[] e = estado.get(m.hueso);
            if (e == null) estado.put(m.hueso, e = new float[]{b.getRotX(), b.getRotY(), b.getRotZ(), 0, 0, 0});
            float meta[] = {b.getRotX(), b.getRotY(), b.getRotZ()};
            muelle(e, meta, m.hz, m.freno, dt);
            pon(b, e);
        }
        // sollozo, miedo o rabia: un temblor fino, después del muelle para que no se pierda
        if (p.tiembla > 0) {
            float q = p.tiembla * (0.6F + 0.4F * Mth.sin(t * 2.3F));
            suma(huesos, "cuerpo", q * 1.1F * Mth.sin(t * 43), q * 0.6F * Mth.sin(t * 37 + 1), 0);
            suma(huesos, "cabeza", q * 0.9F * Mth.sin(t * 47 + 2), 0, q * Mth.sin(t * 39));
            suma(huesos, "garra_d", q * 3 * Mth.sin(t * 51), 0, 0);
            suma(huesos, "garra_i", q * 3 * Mth.sin(t * 49 + 1), 0, 0);
        }

        // el pelo, la falda y la cola sienten cada arranque, cada frenazo y cada giro
        float[] cabeza = estado.get("cabeza"), cuerpo = estado.get("cuerpo");
        float vx = cabeza == null ? 0 : -(cabeza[3] + (cuerpo == null ? 0 : cuerpo[3])) * Mth.RAD_TO_DEG * 0.1F, vz = cabeza == null ? 0 : (cabeza[5] + (cuerpo == null ? 0 : cuerpo[5])) * Mth.RAD_TO_DEG * 0.1F;
        float gira = dt <= 0 ? 0 : Mth.clamp(Mth.wrapDegrees(yaw - yawAntes) / dt * 0.07F, -26, 26);
        if (dt > 0) yawAntes = yaw;
        for (Cuelga c : CUELGAN) {
            GeoBone b = huesos.apply(c.hueso);
            if (b == null) continue;
            float[] e = estado.get(c.hueso);
            if (e == null) estado.put(c.hueso, e = new float[]{b.getRotX(), b.getRotY(), b.getRotZ(), 0, 0, 0});
            float ax = Mth.clamp(-vx + cae * 0.7F, -34, 34) * c.tira, az = Mth.clamp(-vz + ladea * 0.6F + gira, -30, 30) * c.tira;
            float[] meta = {b.getRotX() - ax * Mth.DEG_TO_RAD, b.getRotY(), b.getRotZ() + az * Mth.DEG_TO_RAD};
            muelle(e, meta, c.hz, c.freno, dt);
            pon(b, e);
        }
        if (huesos.apply("ala_d") != null && p.nombre.equals("bell")) alas(huesos, t, dt);
    }

    /** Nunca baten igual: ráfagas cuando empuja, y medio planeo cuando se queda quieta. */
    private void alas(Function<String, GeoBone> huesos, float t, float dt) {
        float rafaga = 0.5F + 0.5F * Mth.sin(t * 1.9F + 1.3F * Mth.sin(t * 0.83F)), fuerza = Mth.clamp(0.42F + 0.4F * rafaga + brio * 0.6F, 0, 1.3F);
        aleteo += dt * Mth.TWO_PI * (6.5F + 4 * rafaga + 6 * brio);
        for (int s = -1; s <= 1; s += 2) {
            String l = s > 0 ? "_d" : "_i";
            // baja más deprisa de lo que sube, y el ala de atrás va media vuelta tarde
            float a = Mth.sin(aleteo + 0.35F * Mth.sin(aleteo)), b = Mth.sin(aleteo - 0.9F + 0.35F * Mth.sin(aleteo - 0.9F));
            fija(huesos.apply("ala" + l), 6 * fuerza * Mth.cos(aleteo), s * (-20 + 30 * fuerza * a), s * (4 + 7 * fuerza * Mth.sin(aleteo + 1)));
            fija(huesos.apply("ala_baja" + l), 4 * fuerza * Mth.cos(aleteo - 0.9F), s * (-17 + 24 * fuerza * b), s * 3 * fuerza * Mth.sin(aleteo));
        }
    }

    private static void mirar(Personaje p, float parcial, float yaw, float cae, Function<String, GeoBone> huesos) {
        Vec3 d = p.mira.subtract(p.getPosition(parcial).add(0, p.getEyeHeight(), 0));
        float y = Mth.clamp(Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90 - yaw), -62, 62), x = Mth.clamp((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())), -38, 38);
        // el pecho pone un poco y la cabeza el resto; al volar tendida, la cabeza se endereza
        suma(huesos, "cuerpo", x * 0.12F, y * 0.22F, 0);
        suma(huesos, "cabeza", x * 0.6F - cae * 0.75F, y * 0.62F, -y * 0.08F);
    }

    private static void muelle(float[] e, float[] meta, float hz, float freno, float dt) {
        float w = Mth.TWO_PI * hz;
        for (float falta = dt; falta > 1e-5F; falta -= 0.008F) {
            float h = Math.min(falta, 0.008F);
            for (int i = 0; i < 3; i++) {
                e[i + 3] += ((meta[i] - e[i]) * w * w - 2 * freno * w * e[i + 3]) * h;
                e[i] += e[i + 3] * h;
            }
        }
    }

    private static void pon(GeoBone b, float[] e) {
        b.setRotX(e[0]);
        b.setRotY(e[1]);
        b.setRotZ(e[2]);
    }

    /** En grados y con los signos de las animaciones: x positiva inclina o mira abajo. */
    private static void suma(Function<String, GeoBone> huesos, String n, float x, float y, float z) {
        GeoBone b = huesos.apply(n);
        if (b == null) return;
        b.setRotX(b.getRotX() - x * Mth.DEG_TO_RAD);
        b.setRotY(b.getRotY() - y * Mth.DEG_TO_RAD);
        b.setRotZ(b.getRotZ() + z * Mth.DEG_TO_RAD);
    }

    private static void fija(GeoBone b, float x, float y, float z) {
        if (b == null) return;
        b.setRotX(-x * Mth.DEG_TO_RAD);
        b.setRotY(-y * Mth.DEG_TO_RAD);
        b.setRotZ(z * Mth.DEG_TO_RAD);
    }
}
