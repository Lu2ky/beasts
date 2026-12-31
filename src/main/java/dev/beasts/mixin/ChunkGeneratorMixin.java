package dev.beasts.mixin;

import dev.beasts.mundo.BosqueMuerto;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Aquí se juntan por primera vez la semilla, el terreno y las estructuras: el bosque ya puede saber dónde está. */
@Mixin(ChunkGenerator.class)
abstract class ChunkGeneratorMixin {
    @Inject(method = "createState", at = @At("HEAD"))
    private void beasts$bosque(HolderLookup<StructureSet> conjuntos, RandomState azar, long semilla, CallbackInfoReturnable<ChunkGeneratorStructureState> c) {
        BosqueMuerto.preparar((ChunkGenerator) (Object) this, conjuntos, azar, semilla);
    }
}
