package info.mudbourn.mmsrestrict.obtain;

import info.mudbourn.mmsrestrict.Layer;
import info.mudbourn.mmsrestrict.Refunds;
import info.mudbourn.mmsrestrict.RestrictApi;
import info.mudbourn.mmsrestrict.Rule;
import info.mudbourn.mmsrestrict.Stat;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import java.util.ArrayList;
import java.util.List;

public final class Obtain {

    private Obtain() {
    }

    public static void register() {
        LootTableEvents.MODIFY_DROPS.register((table, context, drops) ->
            filterDrops(
                drops,
                context.hasParameter(LootContextParams.BLOCK_STATE)
            )
        );
    }

    public static void filterOffers(MerchantOffers offers) {
        offers.removeIf(offer -> RestrictApi.deny(Layer.OBTAIN, offer.getResult(), Stat.TRADES));
    }

    private static void filterDrops(List<ItemStack> drops, boolean fromBlock) {
        List<ItemStack> refunds = new ArrayList<>();

        drops.removeIf(stack -> {
            if (!RestrictApi.deny(Layer.OBTAIN, stack, Stat.LOOT)) {
                return false;
            }

            if (fromBlock) {
                addRefund(refunds, stack);
            }

            return true;
        });

        drops.addAll(refunds);
    }

    private static void addRefund(List<ItemStack> refunds, ItemStack stack) {
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());

        for (Rule rule : RestrictApi.rules(Layer.OBTAIN, stack)) {
            if (!rule.refunds().containsKey(id)) {
                continue;
            }

            Item item = Refunds.resolve(rule, id);

            if (item == null) {
                return;
            }

            int left = stack.getCount() * rule.refunds().get(id).count();

            rule.add(Stat.REFUNDS, left);

            while (left > 0) {
                ItemStack refund = new ItemStack(item);

                refund.setCount(Math.min(left, refund.getMaxStackSize()));

                left -= refund.getCount();

                refunds.add(refund);
            }

            return;
        }
    }
}
