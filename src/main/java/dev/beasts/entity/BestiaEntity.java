package dev.beasts.entity;

import dev.beasts.Beasts;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.function.Predicate;

public abstract class BestiaEntity extends Monster implements GeoEntity {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final String nombre;
    protected Ataque ataque;
    protected int tickAtaque;
    protected int espera;
    /** Radio de la arena de un jefe, alrededor de donde apareció. */
    public static final int RADIO = 24;
    private static final int MEZCLA = 3;
    private BlockPos casa;
    private boolean habiaObjetivo;
    private boolean furia;
    private int aturdido;
    private long quieto;
    protected boolean rugidoPendiente;
    private final ServerBossEvent barra;

    protected BestiaEntity(EntityType<? extends Monster> tipo, Level nivel, String nombre) {
        super(tipo, nivel);
        this.nombre = nombre;
        this.xpReward = 250;
        this.barra = new ServerBossEvent(tipo.getDescription(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new CazarGoal(this));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 16));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    public int tickDeAtaque() {
        return tickAtaque;
    }

    public Ataque ataqueActual() {
        return ataque;
    }

    /** Lo deja fuera de combate un momento. Falso si ahora no se puede. */
    public boolean aturdir(int ticks) {
        if (aturdido > 0 || !isAlive()) return false;
        ataque = null;
        getNavigation().stop();
        aturdido = ticks;
        triggerAnim("accion", "stun");
        return true;
    }

    /** Espera sin moverse mientras quien pelea mira una cinemática. */
    public void congelar(int ticks, @javax.annotation.Nullable String gesto) {
        quieto = level().getGameTime() + ticks;
        if (gesto == null) return;
        ataque = null;
        rugidoPendiente = false;
        getNavigation().stop();
        triggerAnim("accion", gesto);
    }

    /** Se acabó el aturdimiento: va a hacer algo que no puede fallar. */
    protected void despertar() {
        aturdido = 0;
        quieto = 0;
    }

    public boolean congelado() {
        return level().getGameTime() < quieto;
    }

    /** Pasa un tick aturdido; falso si no lo está. */
    protected boolean sigueAturdido() {
        if (congelado()) {
            getNavigation().stop();
            setDeltaMovement(0, getDeltaMovement().y, 0);
            barra.setProgress(getHealth() / getMaxHealth());
            return true;
        }
        if (aturdido <= 0) return false;
        aturdido--;
        getNavigation().stop();
        setDeltaMovement(0, getDeltaMovement().y, 0);
        barra.setProgress(getHealth() / getMaxHealth());
        if (aturdido % 6 == 0 && level() instanceof ServerLevel nivel) {
            double g = aturdido * 0.35;
            for (int i = 0; i < 3; i++) nivel.sendParticles(Beasts.DESTELLO.get(), getX() + Math.cos(g + i * 2.1) * getBbWidth() * 0.7, getY() + getBbHeight() + 0.2, getZ() + Math.sin(g + i * 2.1) * getBbWidth() * 0.7, 2, 0.05, 0.05, 0.05, 0.01);
        }
        return true;
    }

    public void empezar(Ataque a) {
        if (aturdido > 0 || congelado()) return;
        ataque = a;
        // la animación empieza con unos ticks de mezcla: el golpe espera lo mismo para caer a la vez
        tickAtaque = -MEZCLA;
        getNavigation().stop();
        triggerAnim("accion", a.animacion());
    }

    /** Distancia horizontal a la que se detiene y ataca. */
    public abstract double alcance();

    public abstract Ataque elegirAtaque(LivingEntity objetivo, double distancia);

    protected abstract void impacto(Ataque a, int tick);

    protected abstract Ataque rugido();

    protected abstract int ticksMuerte();

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (espera > 0) espera--;
        barra.setProgress(getHealth() / getMaxHealth());
        if (esJefe()) {
            vigilarArena();
        }
        LivingEntity objetivo = getTarget();
        if (furia && getHealth() >= getMaxHealth()) enfurecer(false);
        // A media vida entra en furia: más rápido, pega más y casi no descansa.
        if (esJefe() && !furia && getHealth() < getMaxHealth() / 2) {
            enfurecer(true);
            rugidoPendiente = rugido() != null;
        }
        if (rugidoPendiente && ataque == null) {
            rugidoPendiente = false;
            empezar(rugido());
        }
        if (objetivo != null && !habiaObjetivo && ataque == null && rugido() != null) empezar(rugido());
        habiaObjetivo = objetivo != null;
        if (ataque != null) {
            tickAtaque++;
            if (objetivo != null && tickAtaque < ataque.impacto()) mirar(objetivo);
            impacto(ataque, tickAtaque);
            if (ataque != null && tickAtaque >= ataque.duracion()) {
                ataque = null;
                espera = descanso();
            }
        }
    }

    /** Punto del salón según el trono: k bloques desde el centro hacia el fondo, l de lado y alto sobre el suelo. */
    protected Vec3 enTrono(double k, double l, double alto) {
        double g = dev.beasts.mundo.Plano.obtener().puerta();
        return casa().getBottomCenter().add(-Math.cos(g) * k - Math.sin(g) * l, alto, -Math.sin(g) * k + Math.cos(g) * l);
    }

    protected boolean esAsiento(Vec3 p) {
        return level().getBlockState(BlockPos.containing(p).below()).is(dev.beasts.mundo.Bosque.MUSGO.get());
    }

    protected void marcador(float vida) {
        barra.setProgress(vida);
    }

    protected boolean esJefe() {
        return true;
    }

    /** Pausa entre ataques, en ticks. */
    protected int descanso() {
        return furia ? 3 : 8;
    }

    public BlockPos casa() {
        if (casa == null) casa = blockPosition();
        return casa;
    }

    public void casa(BlockPos p) {
        casa = p;
    }

    // Si no queda ningún jugador en la arena, vuelve a su sitio y recupera un 1 % de vida cada medio segundo.
    private void vigilarArena() {
        Vec3 centro = casa().getBottomCenter();
        if (tickCount % 10 != 0) return;
        if (position().subtract(centro).horizontalDistance() > RADIO + 6) teleportTo(centro.x, centro.y, centro.z);
        for (var p : level().players()) {
            Vec3 d = p.position().subtract(centro);
            if (!p.isSpectator() && p.isAlive() && d.horizontalDistance() <= RADIO && Math.abs(d.y) < 20) return;
        }
        setTarget(null);
        if (getHealth() >= getMaxHealth()) return;
        heal(getMaxHealth() * 0.01F);
        if (level() instanceof ServerLevel nivel) nivel.sendParticles(Beasts.DESTELLO.get(), getX(), getY() + getBbHeight() / 2, getZ(), 6, getBbWidth() / 2, getBbHeight() / 3, getBbWidth() / 2, 0.02);
    }

    /** Suelo firme con aire encima más cercano por debajo del punto, o null. */
    public static Vec3 suelo(Level nivel, Vec3 p, int hondura) {
        BlockPos.MutableBlockPos b = BlockPos.containing(p.x, p.y + 1, p.z).mutable();
        for (int i = 0; i <= hondura + 1; i++, b.move(0, -1, 0)) {
            var forma = nivel.getBlockState(b).getCollisionShape(nivel, b);
            if (!forma.isEmpty() && nivel.getBlockState(b.above()).getCollisionShape(nivel, b.above()).isEmpty()) {
                return new Vec3(p.x, b.getY() + forma.max(net.minecraft.core.Direction.Axis.Y), p.z);
            }
        }
        return null;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (casa != null) tag.putLong("Casa", casa.asLong());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Casa")) casa = BlockPos.of(tag.getLong("Casa"));
    }

    public boolean furia() {
        return furia;
    }

    private void enfurecer(boolean si) {
        furia = si;
        barra.setColor(si ? BossEvent.BossBarColor.PURPLE : BossEvent.BossBarColor.RED);
        var velocidad = getAttribute(Attributes.MOVEMENT_SPEED);
        velocidad.removeModifier(Beasts.id("fury"));
        if (si) velocidad.addTransientModifier(new AttributeModifier(Beasts.id("fury"), 0.3, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    @Override
    public void startSeenByPlayer(ServerPlayer jugador) {
        super.startSeenByPlayer(jugador);
        if (esJefe()) barra.addPlayer(jugador);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer jugador) {
        super.stopSeenByPlayer(jugador);
        barra.removePlayer(jugador);
    }

    public void mirar(LivingEntity o) {
        float yaw = (float) (Math.toDegrees(Math.atan2(o.getZ() - getZ(), o.getX() - getX())) - 90);
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
    }

    /** Daña lo que esté dentro del radio y del arco frontal (grados a cada lado). */
    protected void golpear(Vec3 centro, double radio, double arco, float dano, double empuje, double arriba) {
        Vec3 frente = Vec3.directionFromRotation(0, yBodyRot);
        Predicate<LivingEntity> filtro = e -> e != this && e.isAlive() && !(e instanceof BestiaEntity);
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(radio + 6), filtro)) {
            Vec3 d = e.position().subtract(centro);
            if (Math.hypot(d.x, d.z) > radio + e.getBbWidth() / 2 || Math.abs(d.y) > 5) continue;
            Vec3 desde = e.position().subtract(position()).multiply(1, 0, 1).normalize();
            if (arco < 180 && desde.dot(frente) < Math.cos(Math.toRadians(arco))) continue;
            if (e.hurt(damageSources().mobAttack(this), furia ? dano * 1.3F : dano)) {
                e.push(desde.x * empuje, arriba, desde.z * empuje);
                e.hurtMarked = true;
            }
        }
    }

    protected Vec3 delante(double bloques) {
        return position().add(Vec3.directionFromRotation(0, yBodyRot).scale(bloques));
    }

    @Override
    public boolean hurt(DamageSource fuente, float cantidad) {
        // /kill y el vacío siguen funcionando; lo demás tiene que ser el arma correcta.
        if (!fuente.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !puedeHerir(fuente)) {
            if (!level().isClientSide && isAlive()) rechazar(fuente);
            return false;
        }
        boolean dañado = super.hurt(fuente, cantidad);
        if (dañado && !level().isClientSide && ataque == null && aturdido == 0 && !congelado() && isAlive()) triggerAnim("accion", "hurt");
        return dañado;
    }

    @Override
    public void die(DamageSource fuente) {
        ataque = null;
        barra.setProgress(0);
        super.die(fuente);
    }

    @Override
    protected void tickDeath() {
        if (++deathTime >= ticksMuerte() && !level().isClientSide() && !isRemoved()) {
            level().broadcastEntityEvent(this, (byte) 60);
            remove(Entity.RemovalReason.KILLED);
        }
    }

    /** Si este golpe es del único tipo que le hace daño. */
    protected abstract boolean puedeHerir(DamageSource fuente);

    protected void rechazar(DamageSource fuente) {
    }

    protected SoundEvent sonido(String tipo) {
        return BuiltInRegistries.SOUND_EVENT.get(Beasts.id("entity." + nombre + "." + tipo));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return sonido("idle");
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource fuente) {
        return sonido("hurt");
    }

    @Override
    protected SoundEvent getDeathSound() {
        return sonido("death");
    }

    @Override
    protected float getSoundVolume() {
        return 2.5F;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 160;
    }

    // Las pisadas salen de las animaciones.
    @Override
    protected void playStepSound(BlockPos pos, BlockState estado) {
    }

    protected abstract PlayState movimiento(software.bernie.geckolib.animation.AnimationState<BestiaEntity> estado);

    protected abstract String[] acciones();

    private AnimationController<BestiaEntity> conSonido(AnimationController<BestiaEntity> c) {
        return c.setSoundKeyframeHandler(e -> {
            String id = e.getKeyframeData().getSound();
            // idle, daño y muerte los reproduce el propio juego
            if (id.endsWith(".idle") || id.endsWith(".hurt") || id.endsWith(".death")) return;
            SoundEvent s = BuiltInRegistries.SOUND_EVENT.get(Beasts.id(id));
            if (s != null) level().playLocalSound(getX(), getY(), getZ(), s, SoundSource.HOSTILE, 2.5F, 0.95F + random.nextFloat() * 0.1F, false);
        });
    }

    private static class Accion extends AnimationController<BestiaEntity> {
        Accion(BestiaEntity b) {
            super(b, "accion", MEZCLA, estado -> PlayState.STOP);
        }

        void soltar() {
            stopTriggeredAnimation();
        }
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar registro) {
        Accion accion = new Accion(this);
        registro.add(conSonido(new AnimationController<>(this, "movimiento", 6, estado -> {
            // Una acción acabada se queda en su última pose: desde ahí se funde con el reposo o la marcha, sin tirón.
            if (accion.getAnimationState() == AnimationController.State.PAUSED) {
                accion.soltar();
                estado.getController().forceAnimationReset();
            }
            if (isDeadOrDying()) return estado.setAndContinue(RawAnimation.begin().thenPlayAndHold("animation." + nombre + ".death"));
            return movimiento(estado);
        })));
        for (String a : acciones()) accion.triggerableAnim(a, RawAnimation.begin().thenPlayAndHold("animation." + nombre + "." + a));
        registro.add(conSonido(accion));
    }

    protected PlayState bucle(software.bernie.geckolib.animation.AnimationState<BestiaEntity> estado, String anim) {
        return estado.setAndContinue(RawAnimation.begin().thenLoop("animation." + nombre + "." + anim));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
