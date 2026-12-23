package info.mudbourn.mmsrestrict.terrain;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

import java.util.List;
import java.util.concurrent.CompletableFuture;

final class UndoJob extends TileJob {

    private final UndoStore.Entry entry;

    UndoJob(
        ServerLevel level,
        UndoStore.Entry entry,
        List<ChunkPos> chunks
    ) {
        super(
            level,
            1,
            chunks,
            false
        );

        this.entry = entry;
    }

    @Override
    String label() {
        return "Undo of \"" + entry.label() + "\"";
    }

    @Override
    String result() {
        entry.delete();

        return "Restored " + chunksDone + " chunks from before \"" + entry.label() + "\"";
    }

    @Override
    CompletableFuture<List<ChunkEdit>> prepare(List<ChunkPos> tile) {
        return TerrainJobs.background(() -> tile.stream().map(this::read).toList());
    }

    private ChunkEdit read(ChunkPos pos) {
        CompoundTag tag = entry.read(pos);

        return tag.contains(BiomeEdit.BIOMES)
            ? BiomeEdit.read(
                level,
                pos,
                tag
            )
            : new RebuildEdit(ChunkImage.read(
                level,
                pos,
                tag
            ));
    }
}
