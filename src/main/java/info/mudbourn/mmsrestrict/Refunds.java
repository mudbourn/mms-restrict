package info.mudbourn.mmsrestrict;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class Refunds {

    private static final Logger LOG = LoggerFactory.getLogger("mms_restrict");

    private static final Set<String> UNRESOLVED = ConcurrentHashMap.newKeySet();

    private Refunds() {
    }

    public static Item resolve(Rule rule, Identifier removed) {
        Identifier target = rule.refunds().get(removed).item();

        Optional<Item> item = BuiltInRegistries.ITEM.getOptional(target);

        if (item.isEmpty() && UNRESOLVED.add(rule.name() + "/" + removed)) {
            LOG.warn(
                "Rule '{}': refund '{}' for '{}' is not an item, deleting without refund",
                rule.name(),
                target,
                removed
            );
        }

        return item.orElse(null);
    }
}
