package info.mudbourn.mmsrestrict.terrain;

import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Comparator;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

final class RebuildTally {

    private static final int SHOWN = 8;

    int blockEntities;

    int entities;

    final Set<String> cutStructures = new TreeSet<>();

    private final Reference2IntOpenHashMap<Block> replaced = new Reference2IntOpenHashMap<>();

    void replace(BlockState live) {
        replaced.addTo(
            live.getBlock(),
            1
        );
    }

    String describe() {
        String blocks = replaced.reference2IntEntrySet().stream()
            .sorted(Comparator.<Reference2IntMap.Entry<Block>>comparingInt(Reference2IntMap.Entry::getIntValue).reversed())
            .limit(SHOWN)
            .map(entry -> "%s %,d".formatted(
                BuiltInRegistries.BLOCK.getKey(entry.getKey()),
                entry.getIntValue()
            ))
            .collect(Collectors.joining(", "));

        return "%,d blocks and remove %,d block entities (chests, signs and similar) and %,d entities. Most replaced: %s%s".formatted(
            replaced.values().intStream().asLongStream().sum(),
            blockEntities,
            entities,
            blocks.isEmpty() ? "nothing" : blocks,
            cutStructures.isEmpty() ? "" : ". Structures cut by the edge: " + String.join(
                ", ",
                cutStructures
            )
        );
    }
}
