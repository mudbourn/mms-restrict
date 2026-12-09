package info.mudbourn.mmsrestrict.mixin.loot;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

// Alex's Caves cabin maps drew their biome preview when the loot rolled, loading every chunk under the map on the
// main thread (a 17 s tick in a spark profile). Skipping it leaves the map to fill in as the holder explores.
@Pseudo
@Mixin(targets = "com.github.alexmodguy.alexscaves.server.misc.CabinMapLootModifier")
public abstract class CabinMapLootMixin {

    @Redirect(
            method = "doApply",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/MapItem;renderBiomePreviewMap(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;)V"),
            require = 0)
    private void mmsRestrict$skipBiomePreview(ServerLevel level, ItemStack map) {
    }
}
