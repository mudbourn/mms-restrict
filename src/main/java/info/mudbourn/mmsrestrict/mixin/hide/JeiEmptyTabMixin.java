package info.mudbourn.mmsrestrict.mixin.hide;

import info.mudbourn.mmsrestrict.client.ClientRestricted;
import net.minecraft.world.item.CreativeModeTab;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "mezz.jei.library.plugins.vanilla.ingredients.ItemStackListFactory")
public abstract class JeiEmptyTabMixin {

    @Inject(method = "isKnownEmptyTab", at = @At("HEAD"), cancellable = true, require = 0)
    private static void mmsRestrict$hiddenEmptiedTab(CreativeModeTab tab, CallbackInfoReturnable<Boolean> cir) {
        if (!ClientRestricted.hidden().isEmpty()) {
            cir.setReturnValue(true);
        }
    }
}
