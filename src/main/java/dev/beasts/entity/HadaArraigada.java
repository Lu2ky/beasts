package dev.beasts.entity;

import dev.beasts.Beasts;
import dev.beasts.mundo.Ceniza;
import dev.beasts.mundo.Renacer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;

/**
 * Hada que se fundió con un árbol para no arder. No puede salir de él: duerme con la corteza cerrada, y si alguien se acerca abre los ojos.
 * Cuando el bosque revive recuerda quién era, florece y cuida a quien se le acerque.
 */
public class HadaArraigada extends BestiaEntity {
    private static final EntityDataAccessor<Boolean> DESPIERTA = SynchedEntityData.defineId(HadaArraigada.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> VIVA = SynchedEntityData.defineId(HadaArraigada.class, EntityDataSerializers.BOOLEAN);
    private static final Ataque DESPERTAR = new Ataque("wake", 30, 12);
    private static final Ataque LATIGO = new Ataque("lash", 30, 15);
    private static final Ataque RAICES = new Ataque("roots", 40, 20);
    private static final Ataque GRITO = new Ataque("scream", 46, 18);
    /** A qué distancia nota a alguien, y a cuál si va agachado. */
    private static final double OYE = 7, OYE_AGACHADO = 2.6, OLVIDA = 17;
    private int esperaGrito = 60;
    private int solo;

    public HadaArraigada(EntityType<? extends Monster> tipo, Level nivel) {
        super(tipo, nivel, "rooted_fairy");
        xpReward = 12;
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder atributos() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 40).add(Attributes.ARMOR, 4).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.MOVEMENT_SPEED, 0).add(Attributes.FOLLOW_RANGE, 18);
    }

    /** La mete en el hueco del tronco, mirando hacia fuera. */
    public void arraigar(BlockPos hueco, Direction frente) {
        moveTo(hueco.getX() + 0.5, hueco.getY(), hueco.getZ() + 0.5, frente.toYRot(), 0);
        yBodyRot = yHeadRot = getYRot();
        casa(hueco);
        setPersistenceRequired();
    }

    public boolean despierta() {
        return entityData.get(DESPIERTA);
    }

    public boolean viva() {
        return entityData.get(VIVA);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder datos) {
        super.defineSynchedData(datos);
        datos.define(DESPIERTA, false);
        datos.define(VIVA, false);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Viva", viva());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(VIVA, tag.getBoolean("Viva"));
        entityData.set(DESPIERTA, viva());
    }

    // ---------- es parte del árbol: ni anda, ni cae, ni la empujan ----------

    @Override
    protected void registerGoals() {
    }

    @Override
    protected BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
            }
        };
    }

    @Override
    public void travel(Vec3 v) {
        setDeltaMovement(Vec3.ZERO);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity e) {
    }

    @Override
    public void push(double x, double y, double z) {
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean isInWall() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        yBodyRot = yBodyRotO = getYRot();
        if (!level().isClientSide || isDeadOrDying()) return;
        if (viva()) {
            if (random.nextInt(9) == 0) level().addParticle(Beasts.PETALO.get(), getRandomX(1.1), getY() + 0.6 + random.nextDouble() * 2, getRandomZ(1.1), 0, 0.01, 0);
            if (random.nextInt(14) == 0) level().addParticle(Beasts.DESTELLO.get(), getRandomX(1.2), getY() + 1 + random.nextDouble() * 1.6, getRandomZ(1.2), 0, 0.02, 0);
        } else if (random.nextInt(despierta() ? 6 : 26) == 0) level().addParticle(ParticleTypes.WHITE_ASH, getRandomX(0.9), getY() + 0.8 + random.nextDouble() * 1.6, getRandomZ(0.9), 0, 0, 0);
    }

    /** Solo gira la cabeza, y hasta donde deja la corteza. */
    @Override
    public void mirar(LivingEntity o) {
        Vec3 d = o.getEyePosition().subtract(getEyePosition());
        float quiere = (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90), vuelta = Mth.clamp(Mth.wrapDegrees(quiere - getYRot()), -70, 70);
        yHeadRot = Mth.rotLerp(0.35F, yHeadRot, getYRot() + vuelta);
        setXRot(Mth.lerp(0.35F, getXRot(), Mth.clamp((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())), -40, 40)));
    }

    // ---------- lo que hace ----------

    private boolean sirve(Player p) {
        return p.isAlive() && !p.isSpectator() && !p.isCreative();
    }

    @Override
    protected void customServerAiStep() {
        if (!(level() instanceof ServerLevel nivel)) return;
        if (tickCount % 20 == 1 && Renacer.vivo(nivel, blockPosition()) != viva()) florecer(nivel, !viva());
        if (viva()) {
            cuidar(nivel);
            return;
        }
        if (esperaGrito > 0) esperaGrito--;
        LivingEntity o = getTarget();
        if (o == null && tickCount % 5 == 0) {
            Player p = nivel.getNearestPlayer(getX(), getY(), getZ(), OYE, e -> e instanceof Player j && sirve(j));
            if (p != null && distanceTo(p) < (p.isCrouching() ? OYE_AGACHADO : OYE) && hasLineOfSight(p)) avisar(p);
        } else if (o != null) {
            mirar(o);
            solo = !o.isAlive() || o instanceof Player p && !sirve(p) || distanceTo(o) > OLVIDA ? solo + 5 : hasLineOfSight(o) ? 0 : solo + 1;
            if (solo > 100) dormir();
        }
        super.customServerAiStep();
        if (getTarget() != null && ataque == null && espera == 0) {
            Ataque a = elegirAtaque(getTarget(), distanceTo(getTarget()));
            if (a != null) empezar(a);
        }
    }

    /** Se da cuenta de que hay alguien. */
    public void avisar(LivingEntity o) {
        if (viva() || getTarget() != null || !isAlive()) return;
        solo = 0;
        setTarget(o);
        entityData.set(DESPIERTA, true);
    }

    private void dormir() {
        solo = 0;
        ataque = null;
        setTarget(null);
        entityData.set(DESPIERTA, false);
        yHeadRot = getYRot();
        setXRot(0);
    }

    private void florecer(ServerLevel nivel, boolean si) {
        entityData.set(VIVA, si);
        dormir();
        entityData.set(DESPIERTA, si);
        if (!si) return;
        setHealth(getMaxHealth());
        nivel.sendParticles(Beasts.PETALO.get(), getX(), getY() + 1.6, getZ(), 40, 0.7, 0.9, 0.7, 0.05);
        nivel.sendParticles(Beasts.DESTELLO.get(), getX(), getY() + 1.8, getZ(), 24, 0.5, 0.8, 0.5, 0.08);
        playSound(sonido("hum"), 1.4F, 1);
    }

    private void cuidar(ServerLevel nivel) {
        Player p = nivel.getNearestPlayer(this, 7);
        if (p != null) mirar(p);
        if (tickCount % 60 != 0) return;
        for (Player j : nivel.getEntitiesOfClass(Player.class, getBoundingBox().inflate(5), e -> e.isAlive() && !e.isSpectator() && e.getHealth() < e.getMaxHealth())) {
            j.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 110, 0, true, true), this);
            nivel.sendParticles(Beasts.PETALO.get(), j.getX(), j.getY() + 1, j.getZ(), 10, 0.4, 0.6, 0.4, 0.02);
        }
    }

    @Override
    public double alcance() {
        return 3.6;
    }

    @Override
    public Ataque elegirAtaque(LivingEntity o, double d) {
        Vec3 hacia = o.position().subtract(position()).multiply(1, 0, 1).normalize();
        boolean delante = hacia.dot(Vec3.directionFromRotation(0, getYRot())) > 0.1;
        if (esperaGrito == 0 && d < 9 && getHealth() < getMaxHealth() * 0.6F) return GRITO;
        return d < 3.9 && delante ? LATIGO : d < 13 ? RAICES : null;
    }

    @Override
    protected void impacto(Ataque a, int t) {
        if (t != a.impacto() || !(level() instanceof ServerLevel nivel)) return;
        LivingEntity o = getTarget();
        var corteza = new BlockParticleOption(ParticleTypes.BLOCK, Ceniza.LENO.get().defaultBlockState());
        if (a == DESPERTAR) nivel.sendParticles(corteza, getX(), getY() + 1.5, getZ(), 26, 0.4, 0.7, 0.4, 0.1);
        else if (a == LATIGO) {
            golpear(position(), 4.1, 85, 7, 0.9, 0.3);
            Vec3 f = delante(2.4);
            nivel.sendParticles(corteza, f.x, f.y + 1.1, f.z, 14, 1.1, 0.3, 1.1, 0.1);
        } else if (a == RAICES && o != null) {
            // una bajo los pies y otras dos donde vas a estar
            Vec3 v = o.getDeltaMovement().multiply(1, 0, 1).scale(9), w = o instanceof Player ? o.position().subtract(o.xOld, o.yOld, o.zOld).multiply(1, 0, 1).scale(9) : v;
            for (int i = 0; i < 3; i++) Raiz.brotar(this, o.position().add(w.scale(i * 0.6)).add(i == 0 ? 0 : random.nextDouble() - 0.5, 0, i == 0 ? 0 : random.nextDouble() - 0.5), 13 + i * 4, 6);
        } else if (a == GRITO) {
            esperaGrito = 340;
            for (Player p : nivel.getEntitiesOfClass(Player.class, getBoundingBox().inflate(9), this::sirve)) {
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1), this);
                p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 70, 0), this);
            }
            for (int i = 0; i < 28; i++) nivel.sendParticles(ParticleTypes.WHITE_ASH, getX() + Math.cos(i * 0.224) * 3, getY() + 1.4, getZ() + Math.sin(i * 0.224) * 3, 5, 0.5, 0.6, 0.5, 0);
            // las otras la oyen
            if (o != null) for (HadaArraigada h : nivel.getEntitiesOfClass(HadaArraigada.class, getBoundingBox().inflate(26, 14, 26), x -> x != this)) h.avisar(o);
        }
    }

    @Override
    protected Ataque rugido() {
        return DESPERTAR;
    }

    @Override
    protected boolean esJefe() {
        return false;
    }

    @Override
    protected int descanso() {
        return 24;
    }

    @Override
    protected int ticksMuerte() {
        return 56;
    }

    @Override
    protected boolean puedeHerir(DamageSource fuente) {
        return true;
    }

    // Es madera: el hacha le duele más. Florecida, ya no hay quien le haga daño.
    @Override
    public boolean hurt(DamageSource fuente, float cantidad) {
        if (viva() && !fuente.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (level() instanceof ServerLevel nivel) nivel.sendParticles(Beasts.PETALO.get(), getX(), getY() + 1.6, getZ(), 8, 0.4, 0.6, 0.4, 0.04);
            return false;
        }
        if (fuente.getEntity() instanceof LivingEntity l && fuente.isDirect() && l.getMainHandItem().is(ItemTags.AXES)) cantidad *= 1.5F;
        boolean si = super.hurt(fuente, cantidad);
        if (si && !level().isClientSide && fuente.getEntity() instanceof LivingEntity l && !(l instanceof BestiaEntity) && (!(l instanceof Player p) || sirve(p))) avisar(l);
        return si;
    }

    // ---------- cómo se ve y se oye ----------

    @Override
    protected PlayState movimiento(AnimationState<BestiaEntity> estado) {
        return bucle(estado, viva() ? "bloom" : despierta() ? "idle" : "sleep");
    }

    @Override
    protected String[] acciones() {
        return new String[]{"wake", "lash", "roots", "scream", "hurt"};
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return viva() ? sonido("hum") : despierta() ? sonido("idle") : null;
    }

    @Override
    public int getAmbientSoundInterval() {
        return viva() ? 600 : 110;
    }

    @Override
    protected float getSoundVolume() {
        return viva() ? 0.45F : 1.2F;
    }

    @Override
    public SoundSource getSoundSource() {
        return viva() ? SoundSource.NEUTRAL : SoundSource.HOSTILE;
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }
}
