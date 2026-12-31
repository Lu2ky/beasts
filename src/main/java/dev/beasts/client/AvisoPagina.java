package dev.beasts.client;

import dev.beasts.Beasts;
import dev.beasts.item.Objetos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;

/** Aviso arriba a la derecha: el libro acaba de escribir una página. */
public final class AvisoPagina implements Toast {
    private static final ResourceLocation FONDO = Beasts.id("textures/gui/chronicle_toast.png");
    private final Component titulo;

    private AvisoPagina(int capitulo) {
        titulo = Component.translatable("chronicle.beasts." + capitulo + ".title");
    }

    public static void mostrar(int capitulo) {
        var mc = Minecraft.getInstance();
        mc.getToasts().addToast(new AvisoPagina(capitulo));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 0.9F, 1F));
    }

    @Override
    public Visibility render(GuiGraphics g, ToastComponent c, long t) {
        g.blit(FONDO, 0, 0, 160, 32, 0, 0, 320, 64, 320, 64);
        var letra = c.getMinecraft().font;
        g.drawString(letra, Component.translatable("chronicle.beasts.new_page"), 30, 7, 0x8A3A22, false);
        g.drawString(letra, letra.plainSubstrByWidth(titulo.getString(), 122), 30, 18, 0x3A2414, false);
        g.renderFakeItem(Objetos.CRONICA.get().getDefaultInstance(), 8, 8);
        return t >= 5500 * c.getNotificationDisplayTimeMultiplier() ? Visibility.HIDE : Visibility.SHOW;
    }
}
