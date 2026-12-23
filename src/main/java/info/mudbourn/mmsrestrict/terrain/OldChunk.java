package info.mudbourn.mmsrestrict.terrain;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.blending.BlendingData;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.ticks.ProtoChunkTicks;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;

record OldChunk(
    LevelChunkSection[] sections,
    Map<Structure, StructureStart> starts
) {

    static OldChunk of(
        LevelChunk chunk,
        boolean bordering
    ) {
        return new OldChunk(
            bordering
                ? Arrays.stream(chunk.getSections()).map(OldChunk::copy).toArray(LevelChunkSection[]::new)
                : null,
            Map.copyOf(chunk.getAllStarts())
        );
    }

    private static LevelChunkSection copy(LevelChunkSection section) {
        return new LevelChunkSection(
            section.getStates().copy(),
            section.getBiomes().copy()
        );
    }

    ProtoChunk toProto(
        ServerLevel level,
        ChunkPos pos
    ) {
        BlendingData blending = BlendingData.unpack(new BlendingData.Packed(
            level.getMinSectionY(),
            level.getMaxSectionY() + 1,
            Optional.empty()
        ));

        ProtoChunk chunk = new ProtoChunk(
            pos,
            UpgradeData.EMPTY,
            sections,
            new ProtoChunkTicks<>(),
            new ProtoChunkTicks<>(),
            level,
            level.palettedContainerFactory(),
            blending
        );

        chunk.setAllStarts(starts);

        chunk.setPersistedStatus(sections == null ? ChunkStatus.STRUCTURE_STARTS : ChunkStatus.FEATURES);

        return chunk;
    }
}
