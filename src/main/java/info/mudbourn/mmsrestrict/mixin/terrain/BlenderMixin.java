package info.mudbourn.mmsrestrict.mixin.terrain;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import info.mudbourn.mmsrestrict.terrain.ShadowGenerator;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Blender.class)
public class BlenderMixin {

    @ModifyExpressionValue(
        method = "of",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/WorldGenRegion;isOldChunkAround(Lnet/minecraft/world/level/ChunkPos;I)Z"
        )
    )
    private static boolean mmsRestrict$blendShadow(boolean oldChunkAround) {
        return ShadowGenerator.isGenerating() ? ShadowGenerator.isBlending() : oldChunkAround;
    }
}
