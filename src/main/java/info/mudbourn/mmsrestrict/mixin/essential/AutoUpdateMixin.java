package info.mudbourn.mmsrestrict.mixin.essential;

import gg.essential.gui.elementa.state.v2.MutableState;
import gg.essential.util.AutoUpdate;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The pack pins Essential, so its update toast, pause-menu badge and update
 * modal are noise. Mark any pending update as ignored and already seen, and
 * refuse to accept one.
 */
@Mixin(value = AutoUpdate.class, remap = false)
public abstract class AutoUpdateMixin {

    @Shadow @Final private static MutableState<Boolean> updateAvailable;
    @Shadow @Final private static MutableState<Boolean> updateIgnored;
    @Shadow private static boolean seenUpdateToast;

    @Inject(method = "<clinit>", at = @At("TAIL"), require = 0)
    private static void mmsRestrict$noPendingUpdate(CallbackInfo ci) {
        seenUpdateToast = true;
        updateAvailable.set(Boolean.FALSE);
        updateIgnored.set(Boolean.TRUE);
    }

    @Inject(method = "getSeenUpdateToast", at = @At("HEAD"), cancellable = true, require = 0)
    private void mmsRestrict$toastSeen(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(true);
    }

    @Inject(method = {"requiresUpdate", "isUpdateRequired"}, at = @At("HEAD"), cancellable = true, require = 0)
    private void mmsRestrict$notRequired(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }

    @Inject(method = "acceptUpdate", at = @At("HEAD"), cancellable = true, require = 0)
    private void mmsRestrict$noAccept(CallbackInfo ci) {
        ci.cancel();
    }
}
