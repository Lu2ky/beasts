package dev.beasts.mundo;

import dev.beasts.Beasts;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/** Madera cerúlea: la del Árbol del Rey Ogro. Es mágica y no arde. */
public final class Bosque {
    private static final DeferredRegister.Blocks BLOQUES = DeferredRegister.createBlocks(Beasts.MODID);
    private static final DeferredRegister.Items OBJETOS = DeferredRegister.createItems(Beasts.MODID);
    /** En el orden en que salen en el inventario creativo. */
    public static final List<Supplier<? extends Item>> TODOS = new ArrayList<>();

    private static final BlockSetType JUEGO = BlockSetType.register(new BlockSetType("beasts:cerulean"));
    private static final WoodType MADERA = WoodType.register(new WoodType("beasts:cerulean", JUEGO));
    private static final TreeGrower CRECE = new TreeGrower("beasts_cerulean", Optional.empty(),
            Optional.of(ResourceKey.create(Registries.CONFIGURED_FEATURE, Beasts.id("cerulean"))), Optional.empty());

    public static final DeferredBlock<Block> TRONCO_PELADO = pon("stripped_cerulean_log", () -> new RotatedPillarBlock(madera(2)));
    public static final DeferredBlock<Block> LENO_PELADO = pon("stripped_cerulean_wood", () -> new RotatedPillarBlock(madera(2)));
    public static final DeferredBlock<Block> TRONCO = pon("cerulean_log", () -> new Corteza(TRONCO_PELADO));
    public static final DeferredBlock<Block> LENO = pon("cerulean_wood", () -> new Corteza(LENO_PELADO));
    public static final DeferredBlock<Block> SAVIA = pon("moon_sap", () -> new Block(madera(2).lightLevel(s -> 14)));
    public static final DeferredBlock<Block> TABLONES = pon("cerulean_planks", () -> new Block(madera(2)));
    public static final DeferredBlock<Block> RUNICO = pon("runic_cerulean_planks", () -> new Block(madera(2).lightLevel(s -> 7)));
    /** Los del salón durante la pelea (ver Salon). */
    public static final DeferredBlock<Block> AMBAR = pon("amber_sap", () -> new Block(madera(2).lightLevel(s -> 14)));
    public static final DeferredBlock<Block> DORMIDA = pon("dormant_sap", () -> new Block(madera(2).lightLevel(s -> 1)));
    public static final DeferredBlock<Block> AGRIETADO = pon("cracked_cerulean_planks", () -> new Block(madera(2)));
    public static final DeferredBlock<Block> MARCHITO = pon("withered_cerulean_wood", () -> new Block(madera(2)));
    /** El metal de la lanza: crece dentro de las raíces que saca el árbol al florecer. */
    public static final DeferredBlock<Block> RAIZ = pon("raigambre_root", Raiz::new);
    public static final DeferredBlock<Block> MINERAL = pon("raigambre_ore", Mineral::new);
    public static final DeferredBlock<Block> ESCALERAS = pon("cerulean_stairs", () -> new StairBlock(TABLONES.get().defaultBlockState(), madera(2)));
    public static final DeferredBlock<Block> LOSA = pon("cerulean_slab", () -> new SlabBlock(madera(2)));
    public static final DeferredBlock<Block> VALLA = pon("cerulean_fence", () -> new FenceBlock(madera(2)));
    public static final DeferredBlock<Block> PORTILLA = pon("cerulean_fence_gate", () -> new FenceGateBlock(MADERA, madera(2)));
    public static final DeferredBlock<Block> PUERTA = pon("cerulean_door", () -> new DoorBlock(JUEGO, madera(3).noOcclusion()));
    public static final DeferredBlock<Block> TRAMPILLA = pon("cerulean_trapdoor", () -> new TrapDoorBlock(JUEGO, madera(3).noOcclusion().isValidSpawn((s, n, p, e) -> false)));
    public static final DeferredBlock<Block> PLACA = pon("cerulean_pressure_plate", () -> new PressurePlateBlock(JUEGO, madera(0.5F).noCollission()));
    public static final DeferredBlock<Block> BOTON = pon("cerulean_button", () -> new ButtonBlock(JUEGO, 30, madera(0.5F).noCollission()));
    public static final DeferredBlock<Block> HOJAS = pon("cerulean_leaves", () -> new Hojas(0));
    public static final DeferredBlock<Block> HOJAS_FLOR = pon("flowering_cerulean_leaves", () -> new Hojas(9));
    public static final DeferredBlock<Block> MARCHITAS = pon("withered_cerulean_leaves", () -> new Hojas(0));
    // el árbol en flor: pétalos gigantes que aclaran hacia la punta, su corazón de polen y la copa rosa
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty TONO = net.minecraft.world.level.block.state.properties.IntegerProperty.create("shade", 0, 2);
    public static final DeferredBlock<Block> PETALO_GIGANTE = pon("giant_petal", Petalo::new);
    public static final DeferredBlock<Block> CORAZON_FLOR = pon("flower_heart", () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.GOLD).strength(0.6F).sound(SoundType.MOSS).lightLevel(s -> 13)));
    public static final DeferredBlock<Block> ESTAMBRES = pon("stamens", Estambres::new);
    public static final DeferredBlock<Block> RACIMO = pon("fairy_blossom", () -> new Hojas(4, MapColor.COLOR_PINK));
    public static final DeferredBlock<Block> HOJAS_BROTE = pon("budding_leaves", () -> new Hojas(0, MapColor.PLANT));
    public static final DeferredBlock<Block> SAVIA_FLORIDA = pon("blooming_sap", () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2, 3).sound(SoundType.CHERRY_WOOD).lightLevel(s -> 14)));
    public static final DeferredBlock<Block> RETONO = pon("cerulean_sapling", () -> new SaplingBlock(CRECE, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLUE).noCollission().randomTicks().instabreak().sound(SoundType.CHERRY_SAPLING)));
    public static final DeferredBlock<Block> LIANA = pon("cerulean_vine", Liana::new);
    public static final DeferredBlock<Block> MUSGO = pon("cerulean_moss", () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN).strength(0.3F).sound(SoundType.MOSS)));

    private Bosque() {
    }

    public static void registrar(IEventBus bus) {
        Ceniza.cargar();
        BLOQUES.register(bus);
        OBJETOS.register(bus);
    }

    private static BlockBehaviour.Properties madera(float dureza) {
        return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLUE).strength(dureza, 3).sound(SoundType.CHERRY_WOOD);
    }

    static DeferredBlock<Block> pon(String id, Supplier<Block> b) {
        DeferredBlock<Block> r = BLOQUES.register(id, b);
        TODOS.add(id.endsWith("_door") ? OBJETOS.register(id, () -> new net.minecraft.world.item.DoubleHighBlockItem(r.get(), new Item.Properties()))
                : OBJETOS.register(id, () -> new BlockItem(r.get(), new Item.Properties())));
        return r;
    }

    /** Raíz de la Raigambre. Por el lomo le corre la savia, que se ve de lejos y lleva hasta el metal. */
    public static final class Raiz extends Block {
        public static final net.minecraft.world.level.block.state.properties.BooleanProperty SAVIA = net.minecraft.world.level.block.state.properties.BooleanProperty.create("sap");

        Raiz() {
            super(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BROWN).strength(3, 6).sound(SoundType.CHERRY_WOOD).lightLevel(s -> s.getValue(SAVIA) ? 8 : 0));
            registerDefaultState(defaultBlockState().setValue(SAVIA, false));
        }

        @Override
        protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> b) {
            b.add(SAVIA);
        }
    }

    /**
     * Mineral en bruto de Raigambre. Mientras el rey vive está dormido y nada lo rompe. Después se saca en dos fases:
     * un hacha afilada abre la corteza y un pico afilado arranca el metal.
     */
    public static final class Mineral extends Block {
        public static final net.minecraft.world.level.block.state.properties.BooleanProperty VIVO = net.minecraft.world.level.block.state.properties.BooleanProperty.create("alive"), ABIERTO = net.minecraft.world.level.block.state.properties.BooleanProperty.create("open");
        public static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> HACHAS = net.minecraft.tags.ItemTags.create(Beasts.id("sharpened_axes")), PICOS = net.minecraft.tags.ItemTags.create(Beasts.id("sharpened_pickaxes"));

        Mineral() {
            super(BlockBehaviour.Properties.of().mapColor(MapColor.EMERALD).strength(8, 1200).requiresCorrectToolForDrops().lightLevel(s -> !s.getValue(VIVO) ? 7 : s.getValue(ABIERTO) ? 12 : 9)
                    .sound(SoundType.AMETHYST).pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK));
            registerDefaultState(defaultBlockState().setValue(VIVO, true).setValue(ABIERTO, false));
        }

        @Override
        protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> b) {
            b.add(VIVO, ABIERTO);
        }

        private static boolean sirve(BlockState s, net.minecraft.world.entity.player.Player p) {
            return s.getValue(VIVO) && p.getMainHandItem().is(s.getValue(ABIERTO) ? PICOS : HACHAS);
        }

        @Override
        protected float getDestroyProgress(BlockState s, net.minecraft.world.entity.player.Player p, net.minecraft.world.level.BlockGetter n, BlockPos en) {
            // la corteza se corta como un tronco duro; el metal, como piedra dura
            return sirve(s, p) ? p.getDigSpeed((s.getValue(ABIERTO) ? net.minecraft.world.level.block.Blocks.DEEPSLATE : net.minecraft.world.level.block.Blocks.OAK_LOG).defaultBlockState(), en) / 8 / 30 : 0;
        }

        @Override
        public boolean canHarvestBlock(BlockState s, net.minecraft.world.level.BlockGetter n, BlockPos en, net.minecraft.world.entity.player.Player p) {
            return s.getValue(ABIERTO) && sirve(s, p);
        }

        @Override
        public boolean onDestroyedByPlayer(BlockState s, net.minecraft.world.level.Level n, BlockPos en, net.minecraft.world.entity.player.Player p, boolean recoge, net.minecraft.world.level.material.FluidState f) {
            if (s.getValue(ABIERTO) || p.isCreative()) return super.onDestroyedByPlayer(s, n, en, p, recoge, f);
            // primera fase: la corteza salta y deja el metal al aire
            n.setBlock(en, s.setValue(ABIERTO, true), UPDATE_ALL);
            if (n instanceof net.minecraft.server.level.ServerLevel m) {
                double x = en.getX() + 0.5, y = en.getY() + 0.5, z = en.getZ() + 0.5;
                m.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, RAIZ.get().defaultBlockState()), x, y, z, 70, 0.4, 0.4, 0.4, 0.16);
                m.sendParticles(Beasts.DESTELLO.get(), x, y, z, 24, 0.5, 0.5, 0.5, 0.08);
                Salon.sonar(m, net.minecraft.world.phys.Vec3.atCenterOf(en), "creak", 1, 1.25F);
                Salon.sonar(m, net.minecraft.world.phys.Vec3.atCenterOf(en), "heart", 0.7F, 1.6F);
            }
            return false;
        }

        @Override
        protected void attack(BlockState s, net.minecraft.world.level.Level n, BlockPos en, net.minecraft.world.entity.player.Player p) {
            if (!n.isClientSide && !sirve(s, p)) p.displayClientMessage(net.minecraft.network.chat.Component.translatable("mineral.beasts." + (!s.getValue(VIVO) ? "dormido" : s.getValue(ABIERTO) ? "pico" : "hacha")), true);
        }
    }

    /** Tronco que se pela con el hacha. */
    private static class Corteza extends RotatedPillarBlock {
        private final Supplier<Block> pelado;

        Corteza(Supplier<Block> pelado) {
            super(madera(2));
            this.pelado = pelado;
        }

        @Override
        public BlockState getToolModifiedState(BlockState s, UseOnContext c, ItemAbility uso, boolean simular) {
            return uso == ItemAbilities.AXE_STRIP ? pelado.get().defaultBlockState().setValue(AXIS, s.getValue(AXIS)) : super.getToolModifiedState(s, c, uso, simular);
        }
    }

    /** Si es uno de los bloques que solo tiene el árbol en flor. */
    static boolean florida(BlockState b) {
        return b.is(PETALO_GIGANTE.get()) || b.is(CORAZON_FLOR.get()) || b.is(ESTAMBRES.get()) || b.is(RACIMO.get()) || b.is(HOJAS_BROTE.get()) || b.is(SAVIA_FLORIDA.get());
    }

    /** Carne de pétalo: oscura junto al corazón y casi blanca en la punta. Amortigua las caídas. */
    private static class Petalo extends Block {
        Petalo() {
            super(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PINK).strength(0.4F).sound(SoundType.PINK_PETALS));
            registerDefaultState(defaultBlockState().setValue(TONO, 1));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            b.add(TONO);
        }

        @Override
        public void fallOn(Level n, BlockState s, BlockPos p, net.minecraft.world.entity.Entity e, float alto) {
            super.fallOn(n, s, p, e, alto * 0.2F);
        }
    }

    private static class Estambres extends Block {
        Estambres() {
            super(BlockBehaviour.Properties.of().mapColor(MapColor.GOLD).noCollission().instabreak().sound(SoundType.PINK_PETALS).lightLevel(s -> 10));
        }

        @Override
        protected VoxelShape getShape(BlockState s, BlockGetter n, BlockPos p, CollisionContext c) {
            return box(3, 0, 3, 13, 14, 13);
        }

        @Override
        public void animateTick(BlockState s, Level n, BlockPos p, RandomSource azar) {
            if (azar.nextInt(6) == 0) n.addParticle(Beasts.DESTELLO.get(), p.getX() + azar.nextDouble(), p.getY() + 0.9, p.getZ() + azar.nextDouble(), 0, 0.02, 0);
        }
    }

    /** Sueltan hojillas azules, o pétalos si están en flor, que caen despacio. */
    private static class Hojas extends LeavesBlock {
        Hojas(int luz) {
            this(luz, MapColor.COLOR_LIGHT_BLUE);
        }

        Hojas(int luz, MapColor color) {
            super(BlockBehaviour.Properties.of().mapColor(color).strength(0.2F).randomTicks().sound(SoundType.CHERRY_LEAVES).noOcclusion()
                    .lightLevel(s -> luz).isValidSpawn((s, n, p, e) -> false).isSuffocating((s, n, p) -> false).isViewBlocking((s, n, p) -> false));
        }

        @Override
        public void animateTick(BlockState s, Level n, BlockPos p, RandomSource azar) {
            super.animateTick(s, n, p, azar);
            if (azar.nextInt(14) == 0 && !s.is(MARCHITAS.get()) && n.isEmptyBlock(p.below())) {
                n.addParticle(s.is(RACIMO.get()) || s.is(HOJAS_BROTE.get()) ? Beasts.PETALO.get() : Beasts.HOJILLA.get(), p.getX() + azar.nextDouble(), p.getY() - 0.05, p.getZ() + azar.nextDouble(), (azar.nextDouble() - 0.5) * 0.06, -0.02, (azar.nextDouble() - 0.5) * 0.06);
            }
        }
    }

    /** Cuelga de lo que tenga encima; se puede trepar y la punta alumbra. */
    public static class Liana extends Block {
        public static final BooleanProperty PUNTA = BooleanProperty.create("tip");
        private static final VoxelShape FORMA = box(4, 0, 4, 12, 16, 12);

        Liana() {
            super(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_BLUE).noCollission().instabreak().sound(SoundType.CAVE_VINES).lightLevel(s -> s.getValue(PUNTA) ? 11 : 0));
            registerDefaultState(defaultBlockState().setValue(PUNTA, true));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            b.add(PUNTA);
        }

        @Override
        protected VoxelShape getShape(BlockState s, BlockGetter n, BlockPos p, CollisionContext c) {
            return FORMA;
        }

        @Override
        protected boolean canSurvive(BlockState s, LevelReader n, BlockPos p) {
            BlockState arriba = n.getBlockState(p.above());
            return arriba.is(this) || arriba.getBlock() instanceof LeavesBlock || arriba.isFaceSturdy(n, p.above(), Direction.DOWN);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext c) {
            return defaultBlockState().setValue(PUNTA, !c.getLevel().getBlockState(c.getClickedPos().below()).is(this));
        }

        @Override
        protected BlockState updateShape(BlockState s, Direction d, BlockState v, LevelAccessor n, BlockPos p, BlockPos pv) {
            if (!canSurvive(s, n, p)) return Blocks.AIR.defaultBlockState();
            return d == Direction.DOWN ? s.setValue(PUNTA, !v.is(this)) : s;
        }
    }
}
