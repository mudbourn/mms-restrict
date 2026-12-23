package info.mudbourn.mmsrestrict.mixin.terrain;

import info.mudbourn.mmsrestrict.terrain.ShadowGenerator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public class ServerLevelMixin {

    @Inject(
        method = "updatePOIOnBlockStateChange",
        at = @At("HEAD"),
        cancellable = true
    )
    private void mmsRestrict$keepShadowPoiPrivate(
        BlockPos pos,
        BlockState oldState,
        BlockState newState,
        CallbackInfo callback
    ) {
        if (ShadowGenerator.isGenerating()) {
            callback.cancel();
        }
    }

    @Inject(
        method = "onStructureStartsAvailable",
        at = @At("HEAD"),
        cancellable = true
    )
    private void mmsRestrict$keepShadowStartsPrivate(
        ChunkAccess chunk,
        CallbackInfo callback
    ) {
        if (ShadowGenerator.isGenerating()) {
            callback.cancel();
        }
    }
}
