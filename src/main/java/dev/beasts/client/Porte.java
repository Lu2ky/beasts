package dev.beasts.client;

import com.mojang.math.Axis;
import dev.beasts.item.Armadura;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.HashMap;
import java.util.Map;

/**
 * Cómo se mueve quien viste la armadura de Raigambre: planta firme, zancada pesada, carrera inclinada,
 * vuelo suspendido, vuelo lanzado con el arma al frente, despegue y caída con la rodilla en tierra.
 * Cada gesto entra y sale poco a poco, y nunca pisa los golpes ni el uso de objetos.
 */
public final class Porte {
    private static final Map<Integer, Porte> TODOS = new HashMap<>();
    /** Ticks que dura el gesto de aterrizar y el de despegar. */
    private static final int CAE = 22, DESPEGA = 14;

    private int visto, aire, cae = 99, despega = 99;
    private double bajada;
    private boolean volaba;
    // valores en este tick y en el anterior: el dibujo interpola entre los dos
    private final float[] v = new float[8], a = new float[8];
    private static final int QUIETO = 0, CORRE = 1, VUELA = 2, LANZADO = 3, LADEO = 4, SUBE = 5, ENTERA = 6;

    private Porte() {
    }

    static void registrar() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.level == null) {
                TODOS.clear();
                return;
            }
            if (mc.isPaused()) return;
            for (AbstractClientPlayer j : mc.level.players()) {
                if (Armadura.piezas(j) == 4 || Armadura.alas(j)) TODOS.computeIfAbsent(j.getId(), k -> new Porte()).tick(j);
                else TODOS.remove(j.getId());
            }
            TODOS.keySet().removeIf(id -> mc.level.getEntity(id) == null);
        });
        NeoForge.EVENT_BUS.addListener((RenderPlayerEvent.Pre e) -> {
            e.getPoseStack().pushPose();
            Porte p = TODOS.get(e.getEntity().getId());
            if (p != null && libre(e.getEntity())) p.inclinar(e);
        });
        NeoForge.EVENT_BUS.addListener((RenderPlayerEvent.Post e) -> e.getPoseStack().popPose());
    }

    /** Lo abiertas que van las alas (0 a 1) y cuánto baten, para dibujarlas. */
    static float[] alas(LivingEntity e, float parcial) {
        Porte p = TODOS.get(e.getId());
        if (p == null) return new float[]{0, 0, 0};
        float t = e.tickCount + parcial, vuela = p.en(VUELA, parcial), lanzado = p.en(LANZADO, parcial);
        float golpe = Mth.sin(t * 0.62F) * 0.5F * vuela * (1 - lanzado * 0.7F) + Mth.sin(t * 1.7F) * 0.09F * lanzado;
        // el despegue es un solo aletazo enorme; al caer se abren para frenar
        float d = (p.despega + parcial) / DESPEGA, c = (p.cae + parcial) / CAE;
        if (d < 1) golpe += Mth.sin(d * Mth.TWO_PI) * 0.8F * (1 - d);
        float abre = Math.max(vuela, c < 1 ? 1 - Mth.square(c) : 0);
        return new float[]{abre, golpe + Mth.sin(t * 0.09F) * 0.04F, lanzado};
    }

    private static boolean libre(Player j) {
        return !j.isPassenger() && !j.isFallFlying() && !j.isAutoSpinAttack() && !j.isSleeping() && j.isAlive() && (j.getPose() == Pose.STANDING || j.getPose() == Pose.CROUCHING);
    }

    private float en(int i, float parcial) {
        return Mth.lerp(parcial, a[i], v[i]);
    }

    private void hacia(int i, float meta, float prisa) {
        v[i] += (meta - v[i]) * prisa;
    }

    private void tick(AbstractClientPlayer j) {
        System.arraycopy(v, 0, a, 0, v.length);
        Vec3 va = new Vec3(j.getX() - j.xo, j.getY() - j.yo, j.getZ() - j.zo);
        double llano = va.horizontalDistance();
        aire = j.onGround() ? 0 : aire + 1;
        boolean propio = j == net.minecraft.client.Minecraft.getInstance().player;
        // de los demás no llega si vuelan: se nota en que no caen
        boolean vuela = Armadura.alas(j) && (propio ? j.getAbilities().flying : aire > 7 && va.y > -0.55);
        if (vuela && !volaba) despega = 0;
        if (j.onGround() && (volaba && bajada < -0.12 || bajada < -0.75)) cae = 0;
        volaba = vuela;
        bajada = j.onGround() ? 0 : Math.min(va.y, 0);
        cae++;
        despega++;
        if (cae < CAE && llano > 0.12 && cae > 6) cae += 2;
        float rapido = vuela ? (float) Mth.clamp((llano - 0.28) / 0.55, 0, 1) : 0;
        hacia(QUIETO, j.onGround() && llano < 0.03 ? 1 : 0, 0.2F);
        hacia(CORRE, j.onGround() && j.isSprinting() && llano > 0.1 ? 1 : 0, 0.22F);
        hacia(VUELA, vuela ? 1 : 0, 0.26F);
        hacia(LANZADO, rapido, 0.16F);
        hacia(LADEO, vuela ? Mth.clamp(Mth.wrapDegrees(j.getYRot() - j.yRotO) * 0.09F, -1, 1) : 0, 0.14F);
        hacia(SUBE, vuela ? (float) Mth.clamp(va.y * 1.6, -1, 1) : 0, 0.2F);
        hacia(ENTERA, Armadura.piezas(j) == 4 ? 1 : 0, 0.3F);
        visto++;
    }

    /** Fuerza del gesto de aterrizar: entra de golpe, aguanta y se levanta despacio. */
    private float rodilla(float parcial) {
        float c = (cae - 1 + parcial) / CAE;
        return c >= 1 || c < 0 ? 0 : c < 0.1F ? c / 0.1F : c < 0.5F ? 1 : 1 - Mth.square((c - 0.5F) * 2) * (3 - 2 * (c - 0.5F) * 2);
    }

    /** Lo que hace el cuerpo entero: el juego no puede doblar la cintura, así que se inclina todo. */
    private void inclinar(RenderPlayerEvent.Pre e) {
        float q = e.getPartialTick(), k = rodilla(q), lanzado = en(LANZADO, q), vuela = en(VUELA, q);
        float inclina = 13 * en(CORRE, q) * en(ENTERA, q) + 9 * vuela * (1 - lanzado) * Math.min(1, lanzado * 4) + lanzado * (72 - 40 * Math.max(0, en(SUBE, q)) + 14 * Math.max(0, -en(SUBE, q))) + 20 * k;
        float giro = 180 - Mth.rotLerp(q, e.getEntity().yBodyRotO, e.getEntity().yBodyRot);
        var pose = e.getPoseStack();
        float sube = Mth.sin((e.getEntity().tickCount + q) * 0.31F) * 0.07F * vuela * (1 - lanzado);
        pose.translate(0, sube - 0.46F * k, 0);
        pose.mulPose(Axis.YP.rotationDegrees(giro));
        pose.translate(0, 0.9F * Math.max(vuela, 0.2F), 0);
        pose.mulPose(Axis.XP.rotationDegrees(-inclina));
        pose.mulPose(Axis.ZP.rotationDegrees(-32 * en(LADEO, q) * (0.35F + lanzado * 0.65F)));
        pose.translate(0, -0.9F * Math.max(vuela, 0.2F), 0);
        pose.mulPose(Axis.YP.rotationDegrees(-giro));
    }

    private static void lleva(ModelPart p, float w, float x, float y, float z) {
        p.xRot = Mth.lerp(w, p.xRot, x);
        p.yRot = Mth.lerp(w, p.yRot, y);
        p.zRot = Mth.lerp(w, p.zRot, z);
    }

    public static void posar(PlayerModel<?> m, LivingEntity e, float paso, float amplitud, float edad) {
        Porte p = TODOS.get(e.getId());
        if (p == null || !(e instanceof Player j) || !libre(j)) return;
        float q = edad - e.tickCount;
        // la mano en primera persona se dibuja con la edad a cero: ahí no hay porte que valga, el brazo va tal cual
        if (q < -0.5F || q > 1.5F) return;
        float entera = p.en(ENTERA, q), quieto = p.en(QUIETO, q) * entera, corre = p.en(CORRE, q) * entera, vuela = p.en(VUELA, q), lanzado = p.en(LANZADO, q), k = p.rodilla(q);
        // los brazos sueltan la pose para pegar, bloquear, comer o apuntar
        float brazos = j.isUsingItem() || m.attackTime > 0 ? 0 : 1, aire = Mth.sin(edad * 0.07F);
        boolean agachado = j.isCrouching();
        if (!agachado) {
            // en reposo: pecho fuera, pies plantados y brazos separados del cuerpo
            lleva(m.rightArm, quieto * brazos, 0.12F + aire * 0.03F, 0.22F, 0.24F + aire * 0.025F);
            lleva(m.leftArm, quieto * brazos, 0.12F + aire * 0.03F, -0.22F, -0.24F - aire * 0.025F);
            lleva(m.rightLeg, quieto, -0.05F, 0.2F, 0.11F);
            lleva(m.leftLeg, quieto, 0.07F, -0.2F, -0.11F);
            m.body.xRot -= 0.05F * quieto;
            // al andar, los brazos pesan: abiertos y con menos vaivén
            float anda = entera * Math.min(1, amplitud * 2) * (1 - quieto) * (1 - vuela) * (1 - corre), z = Mth.cos(paso * 0.6662F);
            m.rightArm.zRot += 0.17F * anda * brazos;
            m.leftArm.zRot -= 0.17F * anda * brazos;
            m.body.yRot += z * 0.09F * anda;
            m.head.xRot -= 0.03F * anda;
            // corriendo: brazos atrás y zancada larga
            lleva(m.rightArm, corre * brazos, 0.85F - z * 0.35F, 0, 0.3F);
            lleva(m.leftArm, corre * brazos, 0.85F + z * 0.35F, 0, -0.3F);
            m.rightLeg.xRot *= 1 + 0.18F * corre;
            m.leftLeg.xRot *= 1 + 0.18F * corre;
            m.head.xRot -= 0.22F * corre;
        }
        if (vuela > 0.01F) {
            float late = Mth.sin(edad * 0.31F), quietoArriba = vuela * (1 - lanzado), armado = j.getMainHandItem().isEmpty() ? 0 : 1;
            // suspendido: una pierna recogida, brazos abiertos como quien manda
            lleva(m.rightArm, quietoArriba * brazos, -0.18F + late * 0.05F, 0.3F, 0.62F + late * 0.06F);
            lleva(m.leftArm, quietoArriba * brazos, 0.1F + late * 0.05F, -0.3F, -0.74F - late * 0.06F);
            lleva(m.rightLeg, quietoArriba, 0.16F + late * 0.04F, 0.08F, 0.05F);
            lleva(m.leftLeg, quietoArriba, -0.42F + late * 0.05F, -0.1F, -0.04F);
            m.leftLeg.y -= 2.2F * quietoArriba;
            m.leftLeg.z -= 1.2F * quietoArriba;
            // lanzado: cuerpo tendido, y el arma por delante si lleva una
            float temblor = Mth.sin(edad * 1.3F) * 0.03F;
            boolean zurdo = j.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
            lleva(zurdo ? m.leftArm : m.rightArm, lanzado * brazos, armado > 0 ? -2.75F + temblor : 0.28F + temblor, 0, (zurdo ? -1 : 1) * (armado > 0 ? -0.1F : 0.2F));
            lleva(zurdo ? m.rightArm : m.leftArm, lanzado * brazos, 0.28F - temblor, 0, (zurdo ? 1 : -1) * 0.2F);
            lleva(m.rightLeg, lanzado, 0.1F + temblor * 2, 0, 0.05F);
            lleva(m.leftLeg, lanzado, 0.22F - temblor * 2, 0, -0.05F);
            // la cabeza sigue mirando adonde va
            m.head.xRot -= lanzado * (1.1F - 0.6F * Math.max(0, p.en(SUBE, q)));
            // despegue: los brazos bajan de golpe con las alas
            float d = (p.despega - 1 + q) / DESPEGA;
            if (d >= 0 && d < 1) {
                float w = (1 - d) * brazos, baja = d < 0.35F ? 1.9F * (1 - d / 0.35F) : 0;
                lleva(m.rightArm, w, 0.3F, 0, 0.25F + baja);
                lleva(m.leftArm, w, 0.3F, 0, -0.25F - baja);
                m.rightLeg.xRot += 0.35F * (1 - d);
                m.leftLeg.xRot += 0.5F * (1 - d);
            }
        }
        if (k > 0.01F) {
            // rodilla en tierra, puño contra el suelo y el otro brazo atrás
            lleva(m.rightArm, k, -0.75F, -0.15F, 0.06F);
            lleva(m.leftArm, k * brazos, 1.05F, 0, -0.5F);
            lleva(m.leftLeg, k, -1.3F, -0.12F, -0.05F);
            lleva(m.rightLeg, k, 0.95F, 0.1F, 0.06F);
            m.leftLeg.z -= 1.5F * k;
            m.head.xRot += Mth.lerp(k, 0, 0.12F);
        }
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
    }
}
