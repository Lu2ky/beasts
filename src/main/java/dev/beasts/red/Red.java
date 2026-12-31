package dev.beasts.red;

import dev.beasts.Beasts;
import dev.beasts.client.PantallaAfilado;
import dev.beasts.item.MesaAfilado;
import dev.beasts.item.Objetos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** El cliente juega; el servidor decide qué pasa con la espada. */
public final class Red {
    public static final int APROBADO = 40;
    public static final int PERFECTO = 85;

    public record Abrir(BlockPos mesa, int dificultad) implements CustomPacketPayload {
        public static final Type<Abrir> TIPO = new Type<>(Beasts.id("open_sharpening"));
        static final StreamCodec<RegistryFriendlyByteBuf, Abrir> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Abrir::mesa, ByteBufCodecs.VAR_INT, Abrir::dificultad, Abrir::new);

        @Override
        public Type<Abrir> type() {
            return TIPO;
        }
    }

    public record Resultado(BlockPos mesa, int puntos) implements CustomPacketPayload {
        public static final Type<Resultado> TIPO = new Type<>(Beasts.id("sharpening_result"));
        static final StreamCodec<RegistryFriendlyByteBuf, Resultado> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Resultado::mesa, ByteBufCodecs.VAR_INT, Resultado::puntos, Resultado::new);

        @Override
        public Type<Resultado> type() {
            return TIPO;
        }
    }

    /** Una toma que enseña cómo cambia el árbol. */
    public record Cine(BlockPos casa, int cual, int dura, int jefe) implements CustomPacketPayload {
        public static final Type<Cine> TIPO = new Type<>(Beasts.id("cinematic"));
        static final StreamCodec<RegistryFriendlyByteBuf, Cine> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Cine::casa,
                ByteBufCodecs.VAR_INT, Cine::cual, ByteBufCodecs.VAR_INT, Cine::dura, ByteBufCodecs.VAR_INT, Cine::jefe, Cine::new);

        @Override
        public Type<Cine> type() {
            return TIPO;
        }
    }

    /** Ese jugador no quiere ver más. */
    public record Saltar(BlockPos casa) implements CustomPacketPayload {
        public static final Type<Saltar> TIPO = new Type<>(Beasts.id("skip_cinematic"));
        static final StreamCodec<RegistryFriendlyByteBuf, Saltar> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Saltar::casa, Saltar::new);

        @Override
        public Type<Saltar> type() {
            return TIPO;
        }
    }

    /** Empieza la historia, a los ojos de ese jugador. */
    public record Cuenta(BlockPos casa, int escena) implements CustomPacketPayload {
        public static final Type<Cuenta> TIPO = new Type<>(Beasts.id("story"));
        static final StreamCodec<RegistryFriendlyByteBuf, Cuenta> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Cuenta::casa, ByteBufCodecs.VAR_INT, Cuenta::escena, Cuenta::new);

        @Override
        public Type<Cuenta> type() {
            return TIPO;
        }
    }

    /** La ha visto entera, o la ha saltado. */
    public record CuentaFin(int escena) implements CustomPacketPayload {
        public static final Type<CuentaFin> TIPO = new Type<>(Beasts.id("story_end"));
        static final StreamCodec<RegistryFriendlyByteBuf, CuentaFin> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, CuentaFin::escena, CuentaFin::new);

        @Override
        public Type<CuentaFin> type() {
            return TIPO;
        }
    }

    /** Abre la crónica: qué se ha vivido, qué se había leído ya y adónde ir ahora. */
    public record Libro(int vivido, int leido, boolean superficie, java.util.Optional<BlockPos> meta) implements CustomPacketPayload {
        public static final Type<Libro> TIPO = new Type<>(Beasts.id("chronicle"));
        static final StreamCodec<RegistryFriendlyByteBuf, Libro> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Libro::vivido, ByteBufCodecs.VAR_INT, Libro::leido,
                ByteBufCodecs.BOOL, Libro::superficie, ByteBufCodecs.optional(BlockPos.STREAM_CODEC), Libro::meta, Libro::new);

        @Override
        public Type<Libro> type() {
            return TIPO;
        }
    }

    /** Aviso: la crónica tiene una página nueva. */
    public record Pagina(int capitulo) implements CustomPacketPayload {
        public static final Type<Pagina> TIPO = new Type<>(Beasts.id("chronicle_page"));
        static final StreamCodec<RegistryFriendlyByteBuf, Pagina> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Pagina::capitulo, Pagina::new);

        @Override
        public Type<Pagina> type() {
            return TIPO;
        }
    }

    /** Quiere saltar adonde mira, con la armadura de Raigambre. */
    public record Salta(float giro, float cabeceo) implements CustomPacketPayload {
        public static final Type<Salta> TIPO = new Type<>(Beasts.id("blink"));
        static final StreamCodec<RegistryFriendlyByteBuf, Salta> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, Salta::giro, ByteBufCodecs.FLOAT, Salta::cabeceo, Salta::new);

        @Override
        public Type<Salta> type() {
            return TIPO;
        }
    }

    /** Quién ocupa cada mesa: dura hasta que la suelta, aunque la partida ya esté resuelta. */
    private static final class Sesion {
        final ResourceKey<Level> mundo;
        final BlockPos mesa;
        final Item espada;
        final long inicio;
        boolean empezada, resuelta;

        Sesion(ServerPlayer j, BlockPos mesa, Item espada) {
            this.mundo = j.level().dimension();
            this.mesa = mesa;
            this.espada = espada;
            this.inicio = j.level().getGameTime();
        }

        boolean vale(ServerPlayer j) {
            return j != null && j.isAlive() && j.level().dimension() == mundo && j.distanceToSqr(mesa.getCenter()) < 64;
        }
    }

    /** Avisos del cliente que no son una nota. */
    public static final int FALLO = -1, CIERRA = -2, EMPIEZA = -3;
    private static final Map<UUID, Sesion> SESIONES = new HashMap<>();

    public static void registrar(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("1");
        r.playToClient(Abrir.TIPO, Abrir.CODEC, (m, c) -> PantallaAfilado.abrir(m.mesa(), m.dificultad()));
        r.playToClient(Cine.TIPO, Cine.CODEC, (m, c) -> dev.beasts.client.Cinematica.empieza(m));
        r.playToClient(Cuenta.TIPO, Cuenta.CODEC, (m, c) -> dev.beasts.client.EscenaBell.empieza(m));
        r.playToClient(Libro.TIPO, Libro.CODEC, (m, c) -> dev.beasts.client.PantallaCronica.abrir(m));
        r.playToClient(Pagina.TIPO, Pagina.CODEC, (m, c) -> dev.beasts.client.AvisoPagina.mostrar(m.capitulo()));
        r.playToServer(CuentaFin.TIPO, CuentaFin.CODEC, (m, c) -> dev.beasts.mundo.Cuento.acaba((ServerPlayer) c.player(), m.escena()));
        r.playToServer(Salta.TIPO, Salta.CODEC, (m, c) -> dev.beasts.item.Salto.salta((ServerPlayer) c.player(), m.giro(), m.cabeceo()));
        r.playToServer(Saltar.TIPO, Saltar.CODEC, (m, c) -> dev.beasts.mundo.Salon.saltar((ServerPlayer) c.player(), m.casa()));
        r.playToServer(Resultado.TIPO, Resultado.CODEC, (m, c) -> terminar((ServerPlayer) c.player(), m));
    }

    public static void abrir(ServerPlayer jugador, BlockPos mesa, ItemStack espada) {
        ServerLevel nivel = jugador.serverLevel();
        Sesion mia = SESIONES.get(jugador.getUUID());
        if (mia != null) {
            if (mia.vale(jugador)) return;      // doble clic: ya está en ello
            soltar(jugador);
        }
        if (ocupada(nivel, mesa)) {
            jugador.displayClientMessage(Component.translatable("afilado.beasts.ocupada"), true);
            return;
        }
        var estado = nivel.getBlockState(mesa);
        Direction frente = estado.getValue(MesaAfilado.FACING);
        Vec3 sitio = sitio(jugador, mesa, frente);
        if (sitio == null) {
            jugador.displayClientMessage(Component.translatable("afilado.beasts.sin_sitio"), true);
            return;
        }
        SESIONES.put(jugador.getUUID(), new Sesion(jugador, mesa, espada.getItem()));
        // El personaje se coloca delante de la mesa, mirando hacia ella.
        jugador.teleportTo(nivel, sitio.x, sitio.y, sitio.z, frente.getOpposite().toYRot(), 0);
        nivel.setBlock(mesa, estado.setValue(MesaAfilado.EN_USO, true), 3);
        nivel.scheduleTick(mesa, estado.getBlock(), 1200);
        PacketDistributor.sendToPlayer(jugador, new Abrir(mesa, Objetos.dificultad(espada)));
    }

    /** Hueco delante de la mesa donde el jugador cabe de pie y pisa firme (vale una alfombra o una losa), o null. */
    private static Vec3 sitio(ServerPlayer j, BlockPos mesa, Direction frente) {
        Vec3 base = new Vec3(mesa.getX() + 0.5 + frente.getStepX() * 1.18, mesa.getY(), mesa.getZ() + 0.5 + frente.getStepZ() * 1.18);
        for (double alto : new double[]{0, 0.0625, 0.125, 0.25, 0.5}) {
            Vec3 p = base.add(0, alto, 0);
            AABB caja = j.getDimensions(Pose.STANDING).makeBoundingBox(p);
            if (!j.level().noCollision(j, caja.deflate(1.0E-4)) || j.level().containsAnyLiquid(caja)) continue;
            return j.level().noCollision(j, caja.move(0, -0.1, 0)) ? null : p;
        }
        return null;
    }

    /** Si alguien está afilando ahora mismo en esa mesa. */
    public static boolean ocupada(ServerLevel nivel, BlockPos mesa) {
        SESIONES.entrySet().removeIf(e -> es(e.getValue(), nivel, mesa) && !e.getValue().vale(nivel.getServer().getPlayerList().getPlayer(e.getKey())));
        return SESIONES.values().stream().anyMatch(s -> es(s, nivel, mesa));
    }

    private static boolean es(Sesion s, ServerLevel nivel, BlockPos mesa) {
        return s.mundo == nivel.dimension() && s.mesa.equals(mesa);
    }

    /** Deja la mesa libre, con sus herramientas en su sitio. También al desconectarse, y entonces la espada no se gasta. */
    public static void soltar(ServerPlayer jugador) {
        Sesion s = SESIONES.remove(jugador.getUUID());
        ServerLevel nivel = s == null ? null : jugador.server.getLevel(s.mundo);
        if (nivel == null || !nivel.isLoaded(s.mesa)) return;
        var estado = nivel.getBlockState(s.mesa);
        if (estado.is(Objetos.BLOQUE_MESA.get())) nivel.setBlock(s.mesa, estado.setValue(MesaAfilado.EN_USO, false), 3);
    }

    /** Un fallo se lleva una cuarta parte de la durabilidad máxima, sin llegar a romper la herramienta. */
    private static boolean desgastar(ServerPlayer jugador, Sesion s) {
        s.resuelta = true;
        ItemStack util = jugador.getMainHandItem();
        if (!util.is(s.espada)) return false;
        if (util.isDamageableItem() && !jugador.hasInfiniteMaterials()) {
            int maximo = util.getMaxDamage();
            util.setDamageValue(Math.min(maximo - 1, util.getDamageValue() + Mth.ceil(maximo * 0.25F)));
        }
        return true;
    }

    static void terminar(ServerPlayer jugador, Resultado m) {
        Sesion s = SESIONES.get(jugador.getUUID());
        if (s == null || !s.mesa.equals(m.mesa())) return;
        if (m.puntos() == EMPIEZA) {
            s.empezada = true;
            return;
        }
        if (m.puntos() == CIERRA) {
            // Marcharse a mitad cuenta como fallar.
            if (s.empezada && !s.resuelta && desgastar(jugador, s)) {
                jugador.serverLevel().playSound(null, s.mesa, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.5F, 0.8F);
                jugador.displayClientMessage(Component.translatable("afilado.beasts.resultado_mal" + Objetos.tipo(s.espada.getDefaultInstance())), true);
            }
            soltar(jugador);
            return;
        }
        if (s.resuelta) return;
        if (m.puntos() == FALLO) {
            desgastar(jugador, s);
            return;
        }
        s.resuelta = true;
        ItemStack espada = jugador.getMainHandItem();
        ServerLevel nivel = jugador.serverLevel();
        BlockPos p = m.mesa();
        // Nada de resultados sin partida, a distancia, con otra espada o imposiblemente rápidos.
        if (!espada.is(s.espada) || nivel.getGameTime() - s.inicio < 100
                || jugador.distanceToSqr(p.getCenter()) > 64 || !nivel.getBlockState(p).is(Objetos.BLOQUE_MESA.get())) return;
        int puntos = Math.clamp(m.puntos(), 0, 100);
        if (puntos < APROBADO) return;
        ItemStack afilada = espada.transmuteCopy(Objetos.afiladaDe(espada), 1);
        if (puntos >= PERFECTO) {
            afilada.set(DataComponents.ATTRIBUTE_MODIFIERS, Objetos.perfecta(afilada));
            afilada.set(DataComponents.LORE, new ItemLore(List.of(Component.translatable("afilado.beasts.perfecto")
                    .withStyle(st -> st.withColor(0x7FE8FF).withItalic(false)))));
        }
        jugador.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, afilada);
        nivel.playSound(null, p, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 1F, 1.1F);
        if (puntos >= PERFECTO) nivel.playSound(null, p, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.6F, 1.6F);
        nivel.sendParticles(ParticleTypes.CRIT, p.getX() + 0.5, p.getY() + 1.1, p.getZ() + 0.5, 30, 0.2, 0.15, 0.2, 0.4);
    }
}
