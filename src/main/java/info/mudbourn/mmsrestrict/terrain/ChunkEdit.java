package info.mudbourn.mmsrestrict.terrain;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

interface ChunkEdit {

    ChunkPos pos();

    Supplier<CompoundTag> snapshot(
        ServerLevel level,
        LevelChunk chunk
    );

    boolean apply(
        ServerLevel level,
        LevelChunk chunk,
        BooleanSupplier hasTime
    );

    default void finish(
        ServerLevel level,
        LevelChunk chunk
    ) {
    }
}
