package info.mudbourn.mmsrestrict.terrain;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

abstract class TileJob extends TerrainJob {

    private static final int TILE_SHIFT = 3;

    protected int chunksDone;

    private final int chunksTotal;

    private final Deque<List<ChunkPos>> tiles = new ArrayDeque<>();

    private final List<CompletableFuture<?>> writes = new ArrayList<>();

    private final boolean undoable;

    private UndoStore.Entry undo;

    private CompletableFuture<? extends List<? extends ChunkEdit>> prepared;

    private List<? extends ChunkEdit> edits;

    private int applied;

    private boolean started;

    TileJob(
        ServerLevel level,
        int holdRadius,
        Collection<ChunkPos> chunks,
        boolean undoable
    ) {
        super(
            level,
            holdRadius
        );

        this.undoable = undoable;

        this.chunksTotal = chunks.size();

        int minX = chunks.stream().mapToInt(ChunkPos::x).min().orElse(0);

        int minZ = chunks.stream().mapToInt(ChunkPos::z).min().orElse(0);

        Map<ChunkPos, List<ChunkPos>> grouped = new LinkedHashMap<>();

        for (ChunkPos pos : chunks) {
            ChunkPos tile = new ChunkPos(
                pos.x() - minX >> TILE_SHIFT,
                pos.z() - minZ >> TILE_SHIFT
            );

            grouped.computeIfAbsent(
                tile,
                key -> new ArrayList<>()
            ).add(pos);
        }

        tiles.addAll(grouped.values());
    }

    abstract CompletableFuture<? extends List<? extends ChunkEdit>> prepare(List<ChunkPos> tile);

    @Override
    String progress() {
        return label() + ": " + chunksDone + " of " + chunksTotal + " chunks done";
    }

    @Override
    boolean tick(BooleanSupplier hasTime) {
        if (edits != null) {
            applyTile(hasTime);

            return false;
        }

        checkWrites(false);

        if (tiles.isEmpty() || cancelled) {
            checkWrites(true);

            return true;
        }

        List<ChunkPos> tile = tiles.peek();

        tile.forEach(hold::add);

        if (prepared == null && tile.stream().allMatch(hold::ready)) {
            prepared = prepare(tile);
        }

        if (prepared != null && prepared.isDone() && tile.stream().allMatch(hold::ready)) {
            edits = prepared.join();

            prepared = null;

            applied = 0;
        }

        return false;
    }

    @Override
    void finishStarted() {
        while (edits != null) {
            applyTile(() -> true);
        }
    }

    private void applyTile(BooleanSupplier hasTime) {
        while (applied < edits.size()) {
            ChunkEdit edit = edits.get(applied);

            if (!started) {
                started = true;

                save(edit);
            }

            if (!edit.apply(
                level,
                hold.chunk(edit.pos()),
                hasTime
            )) {
                return;
            }

            started = false;

            applied++;

            if (!hasTime.getAsBoolean()) {
                return;
            }
        }

        for (ChunkEdit edit : edits) {
            edit.finish(
                level,
                hold.chunk(edit.pos())
            );
        }

        chunksDone += edits.size();

        edits = null;

        tiles.remove();

        hold.releaseAll();
    }

    private void save(ChunkEdit edit) {
        if (!undoable) {
            return;
        }

        if (undo == null) {
            undo = UndoStore.create(
                level,
                label()
            );
        }

        Supplier<CompoundTag> snapshot = edit.snapshot(
            level,
            hold.chunk(edit.pos())
        );

        writes.add(TerrainJobs.background(() -> {
            undo.write(
                edit.pos(),
                snapshot.get()
            );

            return null;
        }));
    }

    private void checkWrites(boolean wait) {
        writes.removeIf(write -> {
            if (wait || write.isDone()) {
                write.join();

                return true;
            }

            return false;
        });
    }
}
