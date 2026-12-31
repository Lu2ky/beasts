package dev.beasts.item;

import dev.beasts.red.Red;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

/** Clic derecho con una espada: empiezan los minijuegos de afilado. */
public class MesaAfilado extends Block {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    /** Mientras se trabaja, las herramientas salen de la mesa y las mueve el personaje. */
    public static final BooleanProperty EN_USO = BooleanProperty.create("in_use");

    public MesaAfilado(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(EN_USO, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, EN_USO);
    }

    // Por si se quedó marcada sin nadie; mientras alguien siga trabajando, se vuelve a mirar dentro de un minuto.
    @Override
    protected void tick(BlockState estado, ServerLevel nivel, BlockPos pos, RandomSource azar) {
        if (!estado.getValue(EN_USO)) return;
        if (Red.ocupada(nivel, pos)) nivel.scheduleTick(pos, this, 1200);
        else nivel.setBlock(pos, estado.setValue(EN_USO, false), Block.UPDATE_ALL);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite());
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack pila, BlockState estado, Level nivel, BlockPos pos, Player jugador,
                                              InteractionHand mano, BlockHitResult golpe) {
        if (mano != InteractionHand.MAIN_HAND) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (Objetos.afiladaDe(pila) == null) {
            if (!nivel.isClientSide) jugador.displayClientMessage(Component.translatable("afilado.beasts.sin_espada"), true);
        } else if (jugador instanceof ServerPlayer servidor) {
            Red.abrir(servidor, pos, pila);
        }
        return ItemInteractionResult.sidedSuccess(nivel.isClientSide);
    }
}
