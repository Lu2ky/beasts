package dev.beasts.entity;

import dev.beasts.Beasts;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Una de las seis flores del corro. Se planta alrededor del rey, lanza un rayo hasta el techo y se mueve con él:
 * en línea recta, ida y vuelta, o girando alrededor del rey si está en furia.
 * Su sitio depende solo de su edad, así que cliente y servidor lo calculan igual y se mueve sin tirones.
 */
public class Flor extends Entity {
    public static final int VUELA = 16, DISPARA = 34, PARTE = 46, VIAJE = 84, PARA = PARTE + VIAJE, FIN = PARA + 6;
    /** Junto al rey, dentro del círculo, no llega ningún rayo: es el momento de golpearlo. */
    private static final double CERCA = 4.3, LEJOS_FURIA = 12, GIRO = 0.045, GROSOR = 0.9;
    private static final EntityDataAccessor<Vector3f> CENTRO = SynchedEntityData.defineId(Flor.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Float> ANGULO = SynchedEntityData.defineId(Flor.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> LEJOS = SynchedEntityData.defineId(Flor.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> FURIA = SynchedEntityData.defineId(Flor.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Long> NACE = SynchedEntityData.defineId(Flor.class, EntityDataSerializers.LONG);

    private ReyHada rey;
    private int edad = -1;
    private double techo;
    private boolean tapada;

    public Flor(EntityType<? extends Flor> tipo, Level nivel) {
        super(tipo, nivel);
        noPhysics = true;
        noCulling = true;
    }

    /** Seis flores repartidas alrededor del rey; la primera, en la dirección dada. */
    static void corro(ReyHada rey, double angulo) {
        Vec3 c = rey.position();
        for (int i = 0; i < 6; i++) {
            Flor f = new Flor(Beasts.FLOR.get(), rey.level());
            double g = angulo + i * Math.PI / 3;
            f.rey = rey;
            f.entityData.set(CENTRO, c.toVector3f());
            f.entityData.set(ANGULO, (float) g);
            f.entityData.set(FURIA, rey.furia());
            f.entityData.set(NACE, rey.level().getGameTime());
            // hasta dónde llega en línea recta antes de topar con un pilar o la pared
            Vec3 desde = c.add(0, 1.2, 0), hasta = desde.add(Math.cos(g) * 26, 0, Math.sin(g) * 26);
            double d = rey.level().clip(new ClipContext(desde, hasta, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, rey)).getLocation().distanceTo(desde);
            f.entityData.set(LEJOS, (float) Mth.clamp(d - 0.8, CERCA, 21));
            f.setPos(c.add(0, 5.3, 0));
            rey.level().addFreshEntity(f);
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder datos) {
        datos.define(CENTRO, new Vector3f());
        datos.define(ANGULO, 0F);
        datos.define(LEJOS, 0F);
        datos.define(FURIA, false);
        datos.define(NACE, 0L);
    }

    private double radio(int e) {
        double ida = e <= PARTE ? 0 : (1 - Math.cos(Math.PI * 2 * Math.min(1, (e - PARTE) / (double) VIAJE))) / 2;
        return CERCA + ((entityData.get(FURIA) ? LEJOS_FURIA : entityData.get(LEJOS)) - CERCA) * ida;
    }

    private double angulo(int e) {
        double g = entityData.get(ANGULO);
        if (!entityData.get(FURIA) || e <= PARTE) return g;
        // arranca y frena despacio
        double t = Math.min(e, PARA) - PARTE;
        return g + GIRO * (t - 10 * (1 - Math.exp(-t / 10)));
    }

    @Override
    public void tick() {
        baseTick();
        edad = edad < 0 ? (int) Mth.clamp(level().getGameTime() - entityData.get(NACE), 0, FIN) : edad + 1;
        if (level() instanceof ServerLevel nivel && (edad >= FIN || rey == null || !rey.isAlive() || rey.isRemoved() || rey.agonia() || rey.ataqueActual() != ReyHada.CORRO)) {
            nivel.sendParticles(Beasts.PETALO.get(), getX(), getY() + 0.4, getZ(), 14, 0.4, 0.2, 0.4, 0.12);
            discard();
            return;
        }
        colocar();
        BlockPos b = BlockPos.containing(getX(), getY() + 0.6, getZ());
        tapada = !level().getBlockState(b).getCollisionShape(level(), b).isEmpty();
        Vec3 p = position().add(0, 0.6, 0);
        HitResult arriba = level().clip(new ClipContext(p, p.add(0, 40, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        techo = arriba.getLocation().y - getY();
        if (level().isClientSide) chispear(arriba.getLocation());
        else if (edad >= DISPARA && edad < PARA && !tapada) quemar();
    }

    private void colocar() {
        Vector3f c = entityData.get(CENTRO);
        double r = radio(edad), g = angulo(edad), x = c.x + Math.cos(g) * r, z = c.z + Math.sin(g) * r;
        Vec3 s = BestiaEntity.suelo(level(), new Vec3(x, edad <= VUELA ? c.y + 1 : getY() + 1, z), 5);
        double y = s == null ? edad <= VUELA ? c.y : getY() : s.y;
        if (edad <= VUELA) {
            // salta desde lo alto del rey y cae en su sitio
            double t = edad / (double) VUELA, k = 1 - (1 - t) * (1 - t);
            setPos(Mth.lerp(k, c.x, x), Mth.lerp(t * t, c.y + 5.3, y) + Math.sin(t * Math.PI) * 0.8, Mth.lerp(k, c.z, z));
        } else setPos(x, Mth.lerp(0.5, getY(), y), z);
    }

    /** Daña a quien toque la columna, del suelo al techo: saltar no sirve. */
    private void quemar() {
        AABB columna = new AABB(getX() - GROSOR, getY() - 0.5, getZ() - GROSOR, getX() + GROSOR, getY() + techo, getZ() + GROSOR);
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, columna, x -> x.isAlive() && !(x instanceof BestiaEntity))) {
            Vec3 d = e.position().subtract(position()).multiply(1, 0, 1);
            if (d.length() > GROSOR + e.getBbWidth() / 2 || !e.hurt(damageSources().indirectMagic(this, rey), entityData.get(FURIA) ? 15 : 12)) continue;
            d = d.normalize();
            e.push(d.x * 0.5, 0.25, d.z * 0.5);
            e.hurtMarked = true;
        }
    }

    private void chispear(Vec3 arriba) {
        if (tapada || edad <= VUELA) {
            if (!tapada) level().addParticle(Beasts.PETALO.get(), getX(), getY() + 0.3, getZ(), 0, 0, 0);
            return;
        }
        if (edad < DISPARA) {
            // la luz sube por el hilo antes de que salga el rayo
            for (int i = 0; i < 2; i++) level().addParticle(Beasts.DESTELLO.get(), getX() + random.nextGaussian() * 0.5, getY() + 0.4 + random.nextDouble() * 2, getZ() + random.nextGaussian() * 0.5, 0, 0.35, 0);
            return;
        }
        if (edad >= PARA) return;
        int n = edad == DISPARA ? 24 : 2;
        for (int i = 0; i < n; i++) {
            double g = random.nextDouble() * Math.PI * 2, v = 0.12 + random.nextDouble() * 0.2;
            level().addAlwaysVisibleParticle(i % 2 == 0 ? Beasts.PETALO.get() : Beasts.DESTELLO.get(), true, arriba.x, arriba.y - 0.2, arriba.z, Math.cos(g) * v, -0.12, Math.sin(g) * v);
        }
        double g = edad * 0.8 + entityData.get(ANGULO), h = edad % 12 / 12.0 * techo;
        level().addAlwaysVisibleParticle(Beasts.PETALO.get(), true, getX() + Math.cos(g) * 0.8, getY() + h, getZ() + Math.sin(g) * 0.8, 0, 0.1, 0);
    }

    // ---------- para dibujarla ----------

    public float techo() {
        return (float) techo;
    }

    public boolean tapada() {
        return tapada;
    }

    /** Grosor del rayo, de 0 a 1: un hilo de aviso, el fogonazo y al final se apaga. */
    public float rayo(float parcial) {
        float e = edad + parcial;
        if (e < VUELA + 4) return 0;
        if (e < DISPARA) return 0.06F + 0.03F * Mth.sin(e * 1.4F);
        if (e < DISPARA + 6) return 1 + 0.5F * (1 - (e - DISPARA) / 6);
        return e < PARA ? 1 + 0.08F * Mth.sin(e * 0.9F) : Math.max(0, 1 - (e - PARA) / 5);
    }

    /** Cuánto se ha abierto: capullo en el aire, de par en par al disparar. */
    public float abierta(float parcial) {
        float e = edad + parcial;
        if (e < VUELA) return 0.35F + 0.4F * Math.max(0, e) / VUELA;
        if (e < DISPARA) return 0.75F + 0.2F * (e - VUELA) / (DISPARA - VUELA);
        if (e < DISPARA + 6) return 1.35F - 0.2F * (e - DISPARA) / 6;
        return e < PARA ? 1.15F : Math.max(0.05F, 1.15F * (1 - (e - PARA) / 6));
    }

    public float vuelta(float parcial) {
        float e = edad + parcial;
        return e < DISPARA ? e * 6 : DISPARA * 6 + (e - DISPARA) * 14;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(1.5).expandTowards(0, techo, 0);
    }

    // El servidor no la coloca: la calcula cada lado.
    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int pasos) {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
