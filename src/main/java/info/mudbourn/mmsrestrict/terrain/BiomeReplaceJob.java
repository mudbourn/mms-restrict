package info.mudbourn.mmsrestrict.terrain;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

final class BiomeReplaceJob extends TileJob {

    private final Map<ChunkPos, long[]> cells;

    private final Holder<Biome> source;

    private final Holder<Biome> target;

    BiomeReplaceJob(
        ServerLevel level,
        Map<ChunkPos, long[]> cells,
        Holder<Biome> source,
        Holder<Biome> target
    ) {
        super(
            level,
            0,
            cells.keySet(),
            true
        );

        this.cells = cells;

        this.source = source;

        this.target = target;
    }

    @Override
    String label() {
        return "Replace " + source.getRegisteredName() + " with " + target.getRegisteredName();
    }

    @Override
    String result() {
        return "Replaced " + source.getRegisteredName() + " with " + target.getRegisteredName()
            + " in " + chunksDone + " chunks. Blocks are unchanged. Use /mmsrestrict undo to put it back";
    }

    @Override
    CompletableFuture<List<ChunkEdit>> prepare(List<ChunkPos> tile) {
        return CompletableFuture.completedFuture(tile.stream()
            .<ChunkEdit>map(pos -> BiomeEdit.fill(
                pos,
                cells.get(pos),
                source,
                target
            ))
            .toList());
    }
}
