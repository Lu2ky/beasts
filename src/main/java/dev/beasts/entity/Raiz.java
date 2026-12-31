package dev.beasts.entity;

import dev.beasts.Beasts;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/** Raíz que avisa en el suelo, brota de golpe y se retira. */
public class Raiz extends Entity {
    public static final int VIDA = 34;
    private static final EntityDataAccessor<Integer> AVISO = SynchedEntityData.defineId(Raiz.class, EntityDataSerializers.INT);
    private float dano;
    @Nullable
    private LivingEntity duenio;

    public Raiz(EntityType<?> tipo, Level nivel) {
        super(tipo, nivel);
        noPhysics = true;
    }

    /** Brota en ese punto, apoyada en el suelo más cercano. */
    public static void brotar(LivingEntity duenio, Vec3 donde, int aviso, float dano) {
        Vec3 suelo = BestiaEntity.suelo(duenio.level(), donde, 5);
        if (suelo == null) return;
        Raiz r = new Raiz(Beasts.RAIZ.get(), duenio.level());
        r.duenio = duenio;
        r.dano = dano;
        r.entityData.set(AVISO, aviso);
        r.moveTo(suelo.x, suelo.y, suelo.z, duenio.getRandom().nextFloat() * 360, 0);
        duenio.level().addFreshEntity(r);
    }

    /** 0 bajo tierra, 1 fuera del todo. */
    public float altura(float parcial) {
        float t = tickCount + parcial - entityData.get(AVISO);
        if (t <= 0) return 0;
        if (t < 5) return 1 - (1 - t / 5) * (1 - t / 5) * (1 - t / 5);
        float fuera = VIDA - 8;
        return t < fuera ? 1 : Math.max(0, 1 - (t - fuera) / 8);
    }

    @Override
    public void tick() {
        super.tick();
        int t = tickCount - entityData.get(AVISO);
        if (!(level() instanceof ServerLevel nivel)) return;
        var tierra = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ROOTED_DIRT.defaultBlockState());
        if (t < 0 && tickCount % 2 == 0) {
            nivel.sendParticles(tierra, getX(), getY() + 0.1, getZ(), 5, 0.35, 0.02, 0.35, 0);
            nivel.sendParticles(Beasts.DESTELLO.get(), getX(), getY() + 0.15, getZ(), 1, 0.4, 0, 0.4, 0.01);
        }
        if (t == 1) {
            nivel.sendParticles(tierra, getX(), getY() + 0.3, getZ(), 30, 0.4, 0.3, 0.4, 0.2);
            nivel.playSound(null, blockPosition(), SoundEvents.ROOTED_DIRT_BREAK, SoundSource.HOSTILE, 1.4F, 0.6F + random.nextFloat() * 0.3F);
            if (dano > 0) for (LivingEntity e : nivel.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.4, 1, 0.4), x -> !(x instanceof BestiaEntity))) {
                if (e.hurt(duenio != null ? damageSources().mobAttack(duenio) : damageSources().magic(), dano)) {
                    e.push(0, 0.75, 0);
                    e.hurtMarked = true;
                }
            }
        }
        if (t > VIDA) discard();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder datos) {
        datos.define(AVISO, 12);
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
