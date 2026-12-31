package dev.beasts.mixin;

import dev.beasts.client.CieloMuerto;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** El cielo del Bosque Muerto está cubierto, pero allí nunca llueve: ni gotas ni salpicaduras. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @org.spongepowered.asm.mixin.Shadow
    @org.spongepowered.asm.mixin.Final
    private net.minecraft.client.renderer.RenderBuffers renderBuffers;

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/RenderType;waterMask()Lnet/minecraft/client/renderer/RenderType;"))
    private void beasts$brillo(CallbackInfo c) {
        dev.beasts.client.Brillo.vaciar(renderBuffers.bufferSource());
    }

    @Inject(method = "renderSnowAndRain", at = @At("HEAD"), cancellable = true)
    private void beasts$sinLluvia(LightTexture luz, float parcial, double x, double y, double z, CallbackInfo c) {
        if (CieloMuerto.cubierto(1) > 0) c.cancel();
    }

    @Inject(method = "tickRain", at = @At("HEAD"), cancellable = true)
    private void beasts$sinCharcos(Camera camara, CallbackInfo c) {
        if (CieloMuerto.cubierto(1) > 0) c.cancel();
    }
}
