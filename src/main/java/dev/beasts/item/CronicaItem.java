package dev.beasts.item;

import dev.beasts.mundo.Cronica;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** La crónica: se abre con clic derecho. Lo escrito lo guarda cada jugador, no el objeto, así que perderla no borra nada. */
public class CronicaItem extends Item {
    public CronicaItem(Properties p) {
        super(p);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level n, Player j, InteractionHand mano) {
        if (j instanceof ServerPlayer s) Cronica.abrir(s);
        return InteractionResultHolder.sidedSuccess(j.getItemInHand(mano), n.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack s, TooltipContext c, List<Component> t, TooltipFlag f) {
        t.add(Component.translatable("item.beasts.chronicle.tooltip").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }
}
