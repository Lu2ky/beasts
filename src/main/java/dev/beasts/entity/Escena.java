package dev.beasts.entity;

import dev.beasts.Beasts;
import dev.beasts.mundo.Bosque;
import dev.beasts.mundo.Salon;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * Lo que el salón pone en la pelea por su cuenta: el corazón del árbol, flores que curan o estallan y lo que cae del techo.
 * Todo depende de su edad, que cliente y servidor sacan del reloj del mundo, para que lo que se ve sea lo que pasa.
 */
public class Escena extends Entity {
    public enum Tipo { CORAZON, CURA, BOMBA, RAMA, FAROL, BROTE }

    /** El corazón late cada CICLO ticks; entre ABRE y CIERRA se abre, y solo entonces el golpe le llega al rey. */
    public static final int CICLO = 80, ABRE = 58, CIERRA = 74;
    private static final int DESCANSA = 600, ATURDE = 70;
    /** La sombra avisa este tiempo antes de que se suelte, y esto tarda en caer. */
    public static final int AVISO = 26, CAE = 12;
    public static final int MECHA = 17;
    private static final int VIDA_FLOR = 520, BROTA = 14;

    private static final EntityDataAccessor<Integer> TIPO = SynchedEntityData.defineId(Escena.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> NACE = SynchedEntityData.defineId(Escena.class, EntityDataSerializers.LONG);
    /** Corazón: hasta cuándo duerme. Bomba: cuándo se encendió. Capullo: cuándo empezó a nacer el hada. */
    private static final EntityDataAccessor<Long> MARCA = SynchedEntityData.defineId(Escena.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Float> ALTO = SynchedEntityData.defineId(Escena.class, EntityDataSerializers.FLOAT);

    @Nullable
    private BestiaEntity jefe;

    public Escena(EntityType<? extends Escena> tipo, Level nivel) {
        super(tipo, nivel);
        noPhysics = true;
        setNoGravity(true);
    }

    public static Escena poner(BestiaEntity jefe, Tipo tipo, Vec3 donde, float alto) {
        Escena e = new Escena(Beasts.ESCENA.get(), jefe.level());
        e.jefe = jefe;
        e.entityData.set(TIPO, tipo.ordinal());
        e.entityData.set(NACE, jefe.level().getGameTime());
        e.entityData.set(ALTO, alto);
        e.moveTo(donde.x, donde.y, donde.z, tipo == Tipo.CORAZON ? (float) alto : jefe.getRandom().nextFloat() * 360, 0);
        jefe.level().addFreshEntity(e);
        return e;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder datos) {
        datos.define(TIPO, 0);
        datos.define(NACE, 0L);
        datos.define(MARCA, 0L);
        datos.define(ALTO, 0F);
    }

    public Tipo tipo() {
        return Tipo.values()[entityData.get(TIPO)];
    }

    public float edad(float parcial) {
        return level().getGameTime() - entityData.get(NACE) + parcial;
    }

    private int edad() {
        return (int) edad(0);
    }

    // ---------- el capullo gigante ----------

    /** Lo que tarda en cerrarse sobre el ogro, y cuándo se abre y se deshoja contando desde que nace el hada. */
    public static final int CIERRE = 40, ABRE_FLOR = 38, DESHOJA = 66, ACABA = 104;

    /** El capullo que envolvía al ogro pasa a ser del hada; si no había (duelo solo con el hada), brota ya cerrado. */
    public static void nace(BestiaEntity hada) {
        var hay = hada.level().getEntitiesOfClass(Escena.class, hada.getBoundingBox().inflate(6), e -> e.tipo() == Tipo.BROTE);
        Escena e = hay.isEmpty() ? null : hay.get(0);
        if (e == null) {
            Vec3 s = BestiaEntity.suelo(hada.level(), hada.position().add(0, 0.5, 0), 6);
            e = poner(hada, Tipo.BROTE, s == null ? hada.position() : s, 0);
        }
        e.jefe = hada;
        e.entityData.set(MARCA, hada.level().getGameTime());
    }

    /** Ticks desde que empezó a nacer el hada; negativo si el capullo aún se está cerrando. */
    public float nacido(float parcial) {
        long m = entityData.get(MARCA);
        return m == 0 ? -1 : level().getGameTime() - m + parcial;
    }

    // ---------- corazón ----------

    public boolean dormido() {
        return tipo() == Tipo.CORAZON && level().getGameTime() < entityData.get(MARCA);
    }

    private int ciclo() {
        return Math.floorMod(edad(), CICLO);
    }

    public boolean abierto() {
        int c = ciclo();
        return !dormido() && edad() > CICLO / 2 && c >= ABRE && c < CIERRA;
    }

    /** Tamaño del corazón: dos latidos pequeños que avisan y uno grande que lo abre. */
    public float latido(float parcial) {
        float e = edad(parcial), c = Mth.positiveModulo(e, CICLO), sale = Mth.clamp(e / 20, 0, 1);
        if (dormido()) return 0.72F;
        float pulso = 0;
        for (float[] p : new float[][]{{26, .08F, 8}, {42, .12F, 8}}) if (c >= p[0] && c < p[0] + p[2]) pulso = p[1] * Mth.sin((c - p[0]) / p[2] * Mth.PI);
        if (c >= ABRE && c < CIERRA) pulso = 0.42F * Mth.sin(Math.min(1, (c - ABRE) / 5) * Mth.HALF_PI) * Mth.clamp((CIERRA - c) / 4, 0, 1);
        return sale * (1 + pulso);
    }

    @Override
    public boolean isPickable() {
        return tipo() == Tipo.CORAZON && !isRemoved();
    }

    @Override
    public boolean hurt(DamageSource fuente, float cantidad) {
        if (level().isClientSide || tipo() != Tipo.CORAZON || !(fuente.getDirectEntity() instanceof Player p) || !(level() instanceof ServerLevel nivel)) return false;
        Vec3 c = getBoundingBox().getCenter();
        if (abierto() && jefe != null && jefe.isAlive() && jefe.aturdir(ATURDE)) {
            entityData.set(MARCA, level().getGameTime() + DESCANSA);
            Salon.sonar(level(), c, "heart", 2.5F, 1);
            nivel.sendParticles(Beasts.DESTELLO.get(), c.x, c.y, c.z, 120, 0.5, 0.5, 0.5, 0.45);
            nivel.sendParticles(Beasts.PETALO.get(), c.x, c.y, c.z, 60, 0.5, 0.5, 0.5, 0.3);
            // un hilo de savia corre del corazón al rey: se ve qué ha pasado
            Vec3 d = jefe.getBoundingBox().getCenter().subtract(c);
            for (double k = 0; k < 1; k += 0.6 / Math.max(1, d.length())) nivel.sendParticles(Beasts.DESTELLO.get(), c.x + d.x * k, c.y + d.y * k, c.z + d.z * k, 2, 0.08, 0.08, 0.08, 0.02);
            return true;
        }
        // a destiempo las raíces devuelven el golpe
        Salon.sonar(level(), c, "bounce", 1.2F, 0.95F + random.nextFloat() * 0.1F);
        if (!dormido()) {
            Vec3 d = p.position().subtract(position()).multiply(1, 0, 1).normalize();
            p.push(d.x * 0.9, 0.3, d.z * 0.9);
            p.hurtMarked = true;
        }
        return false;
    }

    // ---------- lo que cae ----------

    public float altura(float parcial) {
        float u = Mth.clamp((edad(parcial) - AVISO) / CAE, 0, 1);
        return entityData.get(ALTO) * (1 - u * u);
    }

    /** Cuánto lleva encendida la flor que estalla, de 0 a 1. */
    public float mecha(float parcial) {
        long m = entityData.get(MARCA);
        return tipo() != Tipo.BOMBA || m == 0 ? 0 : Mth.clamp((level().getGameTime() - m + parcial) / MECHA, 0, 1);
    }

    /** Tamaño de la flor: brota y al final se encoge. */
    public float abierta(float parcial) {
        float e = edad(parcial);
        return Mth.clamp(e / BROTA, 0, 1) * Mth.clamp((VIDA_FLOR - e) / 12, 0, 1);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel nivel)) return;
        if (jefe == null || jefe.isRemoved() || !jefe.isAlive()) {
            discard();
            return;
        }
        int t = edad();
        switch (tipo()) {
            case CORAZON -> {
                if (dormido() || t <= CICLO / 2) return;
                int c = ciclo();
                if (c == 26 || c == 42) Salon.sonar(level(), position(), "heartbeat", 1.1F, 0.95F);
                if (c == ABRE) Salon.sonar(level(), position(), "heartbeat", 2.6F, 1.25F);
                if (abierto()) nivel.sendParticles(Beasts.DESTELLO.get(), getX(), getY() + 1, getZ(), 8, 0.7, 0.7, 0.7, 0.05);
            }
            case CURA -> {
                if (t > VIDA_FLOR) discard();
                else if (t > BROTA) {
                    if (t % 12 == 0) nivel.sendParticles(Beasts.DESTELLO.get(), getX(), getY() + 0.8, getZ(), 2, 0.4, 0.3, 0.4, 0.01);
                    Player p = pisa(1.2);
                    if (p == null) return;
                    p.heal(8);
                    p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 0));
                    Salon.sonar(level(), position(), "heal", 1.4F, 1);
                    nivel.sendParticles(ParticleTypes.HEART, p.getX(), p.getY() + 1.4, p.getZ(), 6, 0.4, 0.4, 0.4, 0);
                    nivel.sendParticles(Beasts.DESTELLO.get(), getX(), getY() + 0.6, getZ(), 50, 0.4, 0.4, 0.4, 0.2);
                    discard();
                }
            }
            case BOMBA -> {
                long m = entityData.get(MARCA);
                if (t > VIDA_FLOR) discard();
                else if (m == 0 && t > BROTA && pisa(1.9) != null) {
                    entityData.set(MARCA, level().getGameTime());
                    Salon.sonar(level(), position(), "fuse", 1.4F, 1);
                } else if (m > 0 && level().getGameTime() - m >= MECHA) {
                    herir(nivel, 3.2, 11, 0.9);
                    Salon.sonar(level(), position(), "burst", 1.8F, 0.95F + random.nextFloat() * 0.1F);
                    nivel.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.6, getZ(), 2, 0.6, 0.2, 0.6, 0);
                    nivel.sendParticles(Beasts.PETALO.get(), getX(), getY() + 0.7, getZ(), 110, 0.5, 0.4, 0.5, 0.35);
                    discard();
                }
            }
            case BROTE -> {
                int u = (int) nacido(0);
                if (t == 1) Salon.sonar(level(), position(), "roots", 2.6F, 0.8F);
                if (u < 0) {
                    if (t % 2 == 0) nivel.sendParticles(Beasts.PETALO.get(), getX(), getY() + 0.3, getZ(), 6, 2.2, 0.2, 2.2, 0.03);
                    return;
                }
                if (u == 8 || u == 20 || u == 31) {
                    Salon.sonar(level(), position(), "heartbeat", 2.4F, 1 + u * 0.012F);
                    nivel.sendParticles(Beasts.DESTELLO.get(), getX(), getY() + 2, getZ(), 40, 1.4, 1.6, 1.4, 0.05);
                }
                if (u == ABRE_FLOR) {
                    Salon.sonar(level(), position(), "bloom", 3, 1);
                    nivel.sendParticles(Beasts.PETALO.get(), getX(), getY() + 1.6, getZ(), 160, 0.8, 1, 0.8, 0.4);
                }
                if (u > DESHOJA && u < ACABA && u % 3 == 0) nivel.sendParticles(Beasts.PETALO.get(), getX(), getY() + 0.4, getZ(), 8, 2, 0.2, 2, 0.06);
                if (u > ACABA) discard();
            }
            case RAMA, FAROL -> {
                boolean rama = tipo() == Tipo.RAMA;
                var trozos = new BlockParticleOption(ParticleTypes.BLOCK, rama ? Bosque.MARCHITO.get().defaultBlockState() : net.minecraft.world.level.block.Blocks.SOUL_LANTERN.defaultBlockState());
                if (t < AVISO && t % 3 == 0) {
                    // cae polvo de donde se va a soltar, y un cerco en el suelo marca dónde
                    nivel.sendParticles(trozos, getX(), getY() + entityData.get(ALTO), getZ(), 6, 0.4, 0.1, 0.4, 0);
                    var cerco = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(1, 0.55F, 0.12F), 1.4F);
                    for (int i = 0; i < 18; i++) nivel.sendParticles(cerco, getX() + Math.cos(i * Math.PI / 9) * radio(), getY() + 0.12, getZ() + Math.sin(i * Math.PI / 9) * radio(), 1, 0, 0, 0, 0);
                }
                if (t == AVISO + CAE) {
                    herir(nivel, radio(), rama ? 13 : 8, 0.4);
                    Salon.sonar(level(), position(), "branch", rama ? 1.8F : 1.1F, rama ? 1 : 1.5F);
                    nivel.sendParticles(trozos, getX(), getY() + 0.3, getZ(), rama ? 90 : 50, 0.6, 0.3, 0.6, 0.15);
                    if (!rama) nivel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY() + 0.3, getZ(), 30, 0.5, 0.2, 0.5, 0.05);
                }
                if (t > AVISO + CAE + (rama ? 36 : 4)) {
                    nivel.sendParticles(trozos, getX(), getY() + 0.6, getZ(), 40, 0.5, 0.6, 0.5, 0.05);
                    discard();
                }
            }
        }
    }

    public double radio() {
        return tipo() == Tipo.RAMA ? 2.1 : 1.4;
    }

    @Nullable
    private Player pisa(double r) {
        for (Player p : level().getEntitiesOfClass(Player.class, new AABB(position(), position()).inflate(r, 1.5, r), p -> p.isAlive() && !p.isSpectator() && !p.isCreative())) {
            if (p.position().subtract(position()).horizontalDistance() <= r) return p;
        }
        return null;
    }

    private void herir(ServerLevel nivel, double r, float dano, double empuje) {
        for (LivingEntity e : nivel.getEntitiesOfClass(LivingEntity.class, new AABB(position(), position()).inflate(r, 2.5, r), x -> x.isAlive() && !(x instanceof BestiaEntity))) {
            Vec3 d = e.position().subtract(position()).multiply(1, 0, 1);
            if (d.length() > r + e.getBbWidth() / 2 || !e.hurt(damageSources().indirectMagic(this, jefe), dano)) continue;
            d = d.normalize();
            e.push(d.x * empuje, 0.35, d.z * empuje);
            e.hurtMarked = true;
        }
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(tipo() == Tipo.BROTE ? 9 : 2).expandTowards(0, entityData.get(ALTO) * (tipo() == Tipo.CORAZON ? 0 : 1), 0);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
