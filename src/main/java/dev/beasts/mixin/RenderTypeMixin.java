package dev.beasts.mixin;

import dev.beasts.client.Brillo;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Mientras se dibuja un objeto del mod, el brillo de encantado es el dorado. */
@Mixin(RenderType.class)
abstract class RenderTypeMixin {
    @Inject(method = {"glint", "glintTranslucent", "entityGlint", "entityGlintDirect", "armorEntityGlint"}, at = @At("RETURN"), cancellable = true)
    private static void beasts$dorado(CallbackInfoReturnable<RenderType> c) {
        RenderType t = c.getReturnValue(), mio = Brillo.cambia(t);
        if (mio != t) c.setReturnValue(mio);
    }
}
