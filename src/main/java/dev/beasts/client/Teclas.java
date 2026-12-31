package dev.beasts.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.beasts.item.Armadura;
import dev.beasts.red.Red;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/** Las teclas del mod; se cambian en Opciones > Controles. */
public final class Teclas {
    public static final KeyMapping SALTO = new KeyMapping("key.beasts.blink", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, InputConstants.KEY_Z, "key.categories.beasts");

    private Teclas() {
    }

    static void registrar(IEventBus bus) {
        bus.addListener((RegisterKeyMappingsEvent e) -> e.register(SALTO));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            var j = Minecraft.getInstance().player;
            boolean toca = false;
            while (SALTO.consumeClick()) toca = true;
            if (toca && j != null && Armadura.piezas(j) == 4 && !EscenaBell.activa() && !Cinematica.activa()) PacketDistributor.sendToServer(new Red.Salta(j.getYRot(), j.getXRot()));
        });
    }
}
