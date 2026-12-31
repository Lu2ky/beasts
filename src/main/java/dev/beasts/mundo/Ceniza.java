package dev.beasts.mundo;

import com.mojang.serialization.MapCodec;
import dev.beasts.Beasts;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.registries.DeferredBlock;

import java.util.function.Supplier;

/**
 * Los bloques del Bosque Muerto. Todos llevan {@link #VIVA}: el mismo bloque tiene dos caras, la de ceniza y la de antes del fuego,
 * así que el bosque revive (y vuelve a morir si se pierde la pelea) sin perder ni un bloque por el camino.
 */
public final class Ceniza {
    public static final BooleanProperty VIVA = BooleanProperty.create("alive");
    private static final BlockSetType JUEGO = BlockSetType.register(new BlockSetType("beasts:ashen"));
    private static final WoodType MADERA = WoodType.register(new WoodType("beasts:ashen", JUEGO));

    public static final DeferredBlock<Block> HIERBA = Bosque.pon("ash_grass", () -> new Suelo(SoundType.GRASS, 0.6F));
    public static final DeferredBlock<Block> TIERRA = Bosque.pon("ash_soil", () -> new Suelo(SoundType.GRAVEL, 0.5F));
    public static final DeferredBlock<Block> CAPA = Bosque.pon("ash_layer", Capa::new);
    public static final DeferredBlock<Block> PLANTA = Bosque.pon("burnt_plant", Planta::new);
    public static final DeferredBlock<Block> TRONCO_PELADO = Bosque.pon("stripped_ashen_log", () -> new RotatedPillarBlock(madera(2)));
    public static final DeferredBlock<Block> LENO_PELADO = Bosque.pon("stripped_ashen_wood", () -> new RotatedPillarBlock(madera(2)));
    public static final DeferredBlock<Block> TRONCO = Bosque.pon("ashen_log", () -> new Corteza(TRONCO_PELADO));
    public static final DeferredBlock<Block> LENO = Bosque.pon("ashen_wood", () -> new Corteza(LENO_PELADO));
    public static final DeferredBlock<Block> RAMA = Bosque.pon("ashen_branch", Rama::new);
    public static final DeferredBlock<Block> HOJAS = Bosque.pon("ash_leaves", Hojas::new);
    public static final DeferredBlock<Block> TABLONES = Bosque.pon("ashen_planks", () -> new Block(madera(2)));
    public static final DeferredBlock<Block> ESCALERAS = Bosque.pon("ashen_stairs", () -> new StairBlock(TABLONES.get().defaultBlockState(), madera(2)));
    public static final DeferredBlock<Block> LOSA = Bosque.pon("ashen_slab", () -> new SlabBlock(madera(2)));
    public static final DeferredBlock<Block> VALLA = Bosque.pon("ashen_fence", () -> new FenceBlock(madera(2)));
    public static final DeferredBlock<Block> PORTILLA = Bosque.pon("ashen_fence_gate", () -> new FenceGateBlock(MADERA, madera(2)));
    public static final DeferredBlock<Block> PUERTA = Bosque.pon("ashen_door", () -> new DoorBlock(JUEGO, madera(3).noOcclusion()));
    public static final DeferredBlock<Block> TRAMPILLA = Bosque.pon("ashen_trapdoor", () -> new TrapDoorBlock(JUEGO, madera(3).noOcclusion().isValidSpawn((s, n, p, e) -> false)));
    public static final DeferredBlock<Block> PLACA = Bosque.pon("ashen_pressure_plate", () -> new PressurePlateBlock(JUEGO, madera(0.5F).noCollission()));
    public static final DeferredBlock<Block> BOTON = Bosque.pon("ashen_button", () -> new ButtonBlock(JUEGO, 30, madera(0.5F).noCollission()));
    public static final DeferredBlock<Block> HADA = Bosque.pon("ash_fairy", Estatua::new);
    public static final DeferredBlock<Block> DIBUJO = Bosque.pon("childs_drawing", Dibujo::new);

    private Ceniza() {
    }

    static void cargar() {
    }

    private static BlockBehaviour.Properties madera(float dureza) {
        return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY).strength(dureza, 3).sound(SoundType.CHERRY_WOOD);
    }

    private static MapColor mapa(BlockState s, MapColor vivo, MapColor muerto) {
        return s.getValue(VIVA) ? vivo : muerto;
    }

    /** El estado del bosque para ese bloque, o el mismo si no es suyo. */
    static BlockState conVida(BlockState s, boolean viva) {
        return s.hasProperty(VIVA) ? s.setValue(VIVA, viva) : s;
    }

    /** Lo que el plano de la aldea llama hierba o tierra, aquí es ceniza. */
    static boolean hace(BlockState hay, Block de) {
        return hay.is(de) || hay.is(HIERBA.get()) && de == Blocks.GRASS_BLOCK || hay.is(TIERRA.get()) && (de == Blocks.DIRT || de == Blocks.COARSE_DIRT || de == Blocks.ROOTED_DIRT || de == Blocks.PODZOL || de == Blocks.DIRT_PATH);
    }

    static boolean esCopa(BlockState b) {
        return b.is(HOJAS.get()) || b.is(RAMA.get());
    }

    /** Ceniza que se suelta y cae despacio. */
    private static void cae(Level n, BlockPos p, RandomSource azar) {
        n.addParticle(azar.nextInt(3) == 0 ? ParticleTypes.ASH : ParticleTypes.WHITE_ASH, p.getX() + azar.nextDouble(), p.getY() - 0.05, p.getZ() + azar.nextDouble(), 0, -0.02, 0);
    }

    private static class Suelo extends Block {
        Suelo(SoundType sonido, float dureza) {
            super(Properties.of().mapColor(s -> mapa(s, MapColor.GRASS, MapColor.COLOR_LIGHT_GRAY)).strength(dureza).sound(sonido));
            registerDefaultState(defaultBlockState().setValue(VIVA, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            b.add(VIVA);
        }

        // Arada en vivo es tierra de cultivo corriente; la ceniza no da de comer a nadie.
        @Override
        public BlockState getToolModifiedState(BlockState s, UseOnContext c, ItemAbility uso, boolean simular) {
            return uso == ItemAbilities.HOE_TILL && s.getValue(VIVA) && c.getLevel().isEmptyBlock(c.getClickedPos().above()) ? Blocks.FARMLAND.defaultBlockState() : super.getToolModifiedState(s, c, uso, simular);
        }

        @Override
        public void stepOn(Level n, BlockPos p, BlockState s, Entity e) {
            if (n.isClientSide && !s.getValue(VIVA) && e.getDeltaMovement().horizontalDistanceSqr() > 0.003 && n.random.nextInt(4) == 0)
                n.addParticle(ParticleTypes.WHITE_ASH, e.getX() + (n.random.nextDouble() - 0.5) * 0.6, p.getY() + 1.1, e.getZ() + (n.random.nextDouble() - 0.5) * 0.6, 0, 0.05, 0);
            super.stepOn(n, p, s, e);
        }
    }

    /** Ceniza amontonada; en vivo, un manto de pétalos. */
    private static class Capa extends CarpetBlock {
        Capa() {
            super(Properties.of().mapColor(s -> mapa(s, MapColor.COLOR_PINK, MapColor.COLOR_LIGHT_GRAY)).strength(0.1F).sound(SoundType.PINK_PETALS).replaceable().noCollission().noOcclusion().pushReaction(PushReaction.DESTROY));
            registerDefaultState(defaultBlockState().setValue(VIVA, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            b.add(VIVA);
        }

        @Override
        protected boolean canSurvive(BlockState s, LevelReader n, BlockPos p) {
            return n.getBlockState(p.below()).isFaceSturdy(n, p.below(), Direction.UP);
        }
    }

    public enum Mata implements StringRepresentable {
        HIERBA, HELECHO, ROSA, BLANCA, VIOLETA;

        @Override
        public String getSerializedName() {
            return switch (this) {
                case HIERBA -> "grass";
                case HELECHO -> "fern";
                case ROSA -> "pink";
                case BLANCA -> "white";
                case VIOLETA -> "violet";
            };
        }
    }

    public static final EnumProperty<Mata> MATA = EnumProperty.create("plant", Mata.class);

    /** Tallos secos que recuerdan qué planta eran. */
    private static class Planta extends BushBlock {
        private static final MapCodec<Planta> CODEC = simpleCodec(p -> new Planta());
        private static final VoxelShape FORMA = Block.box(2, 0, 2, 14, 13, 14);

        Planta() {
            super(Properties.of().mapColor(s -> mapa(s, MapColor.PLANT, MapColor.COLOR_LIGHT_GRAY)).noCollission().instabreak().replaceable().sound(SoundType.GRASS).offsetType(OffsetType.XZ).pushReaction(PushReaction.DESTROY));
            registerDefaultState(defaultBlockState().setValue(VIVA, false).setValue(MATA, Mata.HIERBA));
        }

        @Override
        protected MapCodec<? extends BushBlock> codec() {
            return CODEC;
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            b.add(VIVA, MATA);
        }

        @Override
        protected VoxelShape getShape(BlockState s, BlockGetter n, BlockPos p, CollisionContext c) {
            var d = s.getOffset(n, p);
            return FORMA.move(d.x, d.y, d.z);
        }
    }

    private static class Corteza extends RotatedPillarBlock {
        private final Supplier<Block> pelado;

        Corteza(Supplier<Block> pelado) {
            super(madera(2));
            this.pelado = pelado;
            registerDefaultState(defaultBlockState().setValue(VIVA, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            super.createBlockStateDefinition(b);
            b.add(VIVA);
        }

        @Override
        public BlockState getToolModifiedState(BlockState s, UseOnContext c, ItemAbility uso, boolean simular) {
            return uso == ItemAbilities.AXE_STRIP ? pelado.get().defaultBlockState().setValue(AXIS, s.getValue(AXIS)) : super.getToolModifiedState(s, c, uso, simular);
        }
    }

    /** Rama delgada que se une a la madera y a las otras ramas. */
    private static class Rama extends PipeBlock {
        private static final MapCodec<Rama> CODEC = simpleCodec(p -> new Rama());

        Rama() {
            super(0.1875F, madera(1).noOcclusion().pushReaction(PushReaction.DESTROY));
            BlockState s = defaultBlockState().setValue(VIVA, false);
            for (var d : PROPERTY_BY_DIRECTION.values()) s = s.setValue(d, false);
            registerDefaultState(s);
        }

        @Override
        protected MapCodec<? extends PipeBlock> codec() {
            return CODEC;
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            b.add(NORTH, EAST, SOUTH, WEST, UP, DOWN, VIVA);
        }

        private boolean une(BlockState o) {
            return o.is(this) || o.is(TRONCO.get()) || o.is(LENO.get());
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext c) {
            BlockState s = defaultBlockState();
            for (Direction d : Direction.values()) s = s.setValue(PROPERTY_BY_DIRECTION.get(d), une(c.getLevel().getBlockState(c.getClickedPos().relative(d))));
            return s;
        }

        @Override
        protected BlockState updateShape(BlockState s, Direction d, BlockState o, LevelAccessor n, BlockPos p, BlockPos q) {
            return s.setValue(PROPERTY_BY_DIRECTION.get(d), une(o));
        }
    }

    public static final BooleanProperty SECA = BooleanProperty.create("dry"), FLOR = BooleanProperty.create("flowering");

    /**
     * La copa entera está siempre puesta. Muertas, solo se ven las SECA, unas pocas hojas quemadas que siguen colgando;
     * las demás son yemas invisibles que no estorban y de las que vuelve a salir todo.
     */
    private static class Hojas extends Block {
        Hojas() {
            super(Properties.of().mapColor(s -> mapa(s, s.getValue(FLOR) ? MapColor.COLOR_PINK : MapColor.PLANT, s.getValue(SECA) ? MapColor.COLOR_LIGHT_GRAY : MapColor.NONE)).strength(0.2F).sound(SoundType.CHERRY_LEAVES)
                    .noOcclusion().replaceable().pushReaction(PushReaction.DESTROY).isValidSpawn((s, n, p, e) -> false).isSuffocating((s, n, p) -> false).isViewBlocking((s, n, p) -> false));
            registerDefaultState(defaultBlockState().setValue(VIVA, false).setValue(SECA, true).setValue(FLOR, false));
        }

        private static boolean yema(BlockState s) {
            return !s.getValue(VIVA) && !s.getValue(SECA);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            b.add(VIVA, SECA, FLOR);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext c) {
            return defaultBlockState();
        }

        @Override
        protected boolean canBeReplaced(BlockState s, BlockPlaceContext c) {
            return yema(s);
        }

        @Override
        protected RenderShape getRenderShape(BlockState s) {
            return yema(s) ? RenderShape.INVISIBLE : RenderShape.MODEL;
        }

        @Override
        protected VoxelShape getShape(BlockState s, BlockGetter n, BlockPos p, CollisionContext c) {
            return yema(s) ? Shapes.empty() : Shapes.block();
        }

        // La misma luz viva que muerta: así revivir no obliga a recalcular la de medio mapa.
        @Override
        protected int getLightBlock(BlockState s, BlockGetter n, BlockPos p) {
            return 0;
        }

        @Override
        protected boolean propagatesSkylightDown(BlockState s, BlockGetter n, BlockPos p) {
            return true;
        }

        @Override
        public void animateTick(BlockState s, Level n, BlockPos p, RandomSource azar) {
            if (yema(s) || azar.nextInt(s.getValue(VIVA) ? 60 : 10) != 0 || !n.getBlockState(p.below()).getCollisionShape(n, p.below()).isEmpty()) return;
            if (!s.getValue(VIVA)) cae(n, p, azar);
            else if (s.getValue(FLOR)) n.addParticle(ParticleTypes.CHERRY_LEAVES, p.getX() + azar.nextDouble(), p.getY() - 0.05, p.getZ() + azar.nextDouble(), 0, 0, 0);
        }
    }

    public static final IntegerProperty POSE = IntegerProperty.create("pose", 0, 3);

    /** Una de las hadas que no salieron. En vivo se le encienden las alas y una luz se le posa encima. */
    public static class Estatua extends HorizontalDirectionalBlock {
        private static final MapCodec<Estatua> CODEC = simpleCodec(p -> new Estatua());
        private static final VoxelShape ALTA = Block.box(3, 0, 3, 13, 28, 13), BAJA = Block.box(2, 0, 2, 14, 17, 14);

        Estatua() {
            super(Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY).strength(1.2F).sound(SoundType.CALCITE).noOcclusion().lightLevel(s -> s.getValue(VIVA) ? 9 : 0).pushReaction(PushReaction.DESTROY));
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(POSE, 0).setValue(VIVA, false));
        }

        @Override
        protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
            return CODEC;
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            b.add(FACING, POSE, VIVA);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext c) {
            return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()).setValue(POSE, c.getLevel().getRandom().nextInt(4));
        }

        @Override
        protected VoxelShape getShape(BlockState s, BlockGetter n, BlockPos p, CollisionContext c) {
            return s.getValue(POSE) == 1 || s.getValue(POSE) == 3 ? BAJA : ALTA;
        }

        @Override
        public void animateTick(BlockState s, Level n, BlockPos p, RandomSource azar) {
            if (!s.getValue(VIVA)) {
                if (azar.nextInt(12) == 0) n.addParticle(ParticleTypes.WHITE_ASH, p.getX() + azar.nextDouble(), p.getY() + 1.2 + azar.nextDouble(), p.getZ() + azar.nextDouble(), 0, 0, 0);
                return;
            }
            double g = n.getGameTime() * 0.05 + p.getX();
            n.addParticle(Beasts.DESTELLO.get(), p.getX() + 0.5 + Math.cos(g) * 0.55, p.getY() + 1.9 + Math.sin(g * 1.7) * 0.2, p.getZ() + 0.5 + Math.sin(g) * 0.55, 0, 0.004, 0);
            if (azar.nextInt(5) == 0) n.addParticle(Beasts.PETALO.get(), p.getX() + azar.nextDouble(), p.getY() + 0.4 + azar.nextDouble() * 1.4, p.getZ() + azar.nextDouble(), 0, 0.02, 0);
        }
    }

    public static final IntegerProperty TEMA = IntegerProperty.create("subject", 0, 2);

    /** Un dibujo clavado en la pared: el bosque como lo veía alguien pequeño. */
    private static class Dibujo extends HorizontalDirectionalBlock {
        private static final MapCodec<Dibujo> CODEC = simpleCodec(p -> new Dibujo());

        Dibujo() {
            super(Properties.of().mapColor(MapColor.SAND).instabreak().sound(SoundType.WOOL).noOcclusion().noCollission().pushReaction(PushReaction.DESTROY));
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(TEMA, 0).setValue(VIVA, false));
        }

        @Override
        protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
            return CODEC;
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            b.add(FACING, TEMA, VIVA);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext c) {
            if (c.getClickedFace().getAxis().isVertical()) return null;
            return defaultBlockState().setValue(FACING, c.getClickedFace()).setValue(TEMA, c.getLevel().getRandom().nextInt(3));
        }

        @Override
        protected boolean canSurvive(BlockState s, LevelReader n, BlockPos p) {
            Direction d = s.getValue(FACING);
            return n.getBlockState(p.relative(d.getOpposite())).isFaceSturdy(n, p.relative(d.getOpposite()), d);
        }

        @Override
        protected BlockState updateShape(BlockState s, Direction d, BlockState o, LevelAccessor n, BlockPos p, BlockPos q) {
            return d == s.getValue(FACING).getOpposite() && !s.canSurvive(n, p) ? Blocks.AIR.defaultBlockState() : s;
        }

        @Override
        protected VoxelShape getShape(BlockState s, BlockGetter n, BlockPos p, CollisionContext c) {
            return switch (s.getValue(FACING)) {
                case SOUTH -> Block.box(1, 1, 0, 15, 15, 1);
                case EAST -> Block.box(0, 1, 1, 1, 15, 15);
                case WEST -> Block.box(15, 1, 1, 16, 15, 15);
                default -> Block.box(1, 1, 15, 15, 15, 16);
            };
        }
    }
}
