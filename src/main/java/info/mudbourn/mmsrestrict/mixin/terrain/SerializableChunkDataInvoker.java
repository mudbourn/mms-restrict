package info.mudbourn.mmsrestrict.mixin.terrain;

import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Map;

@Mixin(SerializableChunkData.class)
public interface SerializableChunkDataInvoker {

    @Invoker("unpackStructureStart")
    static Map<Structure, StructureStart> mmsRestrict$unpackStarts(
        StructurePieceSerializationContext context,
        CompoundTag tag,
        long seed
    ) {
        throw new AssertionError();
    }

    @Invoker("unpackStructureReferences")
    static Map<Structure, LongSet> mmsRestrict$unpackReferences(
        RegistryAccess registries,
        ChunkPos pos,
        CompoundTag tag
    ) {
        throw new AssertionError();
    }
}
