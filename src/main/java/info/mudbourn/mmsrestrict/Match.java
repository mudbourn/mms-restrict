package info.mudbourn.mmsrestrict;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

import java.util.Arrays;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

// One entry of a rule's match list: an id, an item tag, a whole namespace, or an id with '*' in its path.
public record Match(Kind kind, String raw, String namespace, Identifier id, TagKey<Item> tag, Pattern pattern) {

    public enum Kind {
        ID,
        TAG,
        NAMESPACE,
        GLOB
    }

    public static Match parse(String raw) {
        if (raw.startsWith("#")) {
            Identifier tagId = Identifier.tryParse(raw.substring(1));
            return tagId == null ? null : new Match(Kind.TAG, raw, null, null, TagKey.create(Registries.ITEM, tagId), null);
        }
        if (raw.endsWith(":*")) {
            String namespace = raw.substring(0, raw.length() - 2);
            return Identifier.isValidNamespace(namespace) ? new Match(Kind.NAMESPACE, raw, namespace, null, null, null) : null;
        }
        if (raw.contains("*")) {
            boolean valid = raw.indexOf('*') > raw.indexOf(':') && Identifier.tryParse(raw.replace("*", "")) != null;
            return valid ? new Match(Kind.GLOB, raw, null, null, null, glob(raw)) : null;
        }
        Identifier id = Identifier.tryParse(raw);
        return id == null ? null : new Match(Kind.ID, raw, null, id, null, null);
    }

    // '*' stands for any run of characters.
    public static Pattern glob(String raw) {
        return Pattern.compile(Arrays.stream(raw.split("\\*", -1))
            .map(Pattern::quote)
            .collect(Collectors.joining(".*")));
    }

    public boolean matchesId(Identifier candidate) {
        return switch (kind) {
            case ID -> id.equals(candidate);
            case NAMESPACE -> namespace.equals(candidate.getNamespace());
            case GLOB -> pattern.matcher(candidate.toString()).matches();
            case TAG -> false;
        };
    }
}
