package info.mudbourn.mmsrestrict.terrain;

import net.minecraft.server.level.ServerLevel;

import java.util.function.BooleanSupplier;

abstract class TerrainJob {

    protected final ServerLevel level;

    protected final ChunkHold hold;

    protected volatile boolean cancelled;

    TerrainJob(
        ServerLevel level,
        int holdRadius
    ) {
        this.level = level;

        this.hold = new ChunkHold(
            level,
            holdRadius
        );
    }

    abstract String label();

    abstract String progress();

    abstract String result();

    abstract boolean tick(BooleanSupplier hasTime);

    TerrainJob next() {
        return null;
    }

    void finishStarted() {
    }

    void cancel() {
        cancelled = true;
    }

    void close() {
        hold.releaseAll();
    }
}
