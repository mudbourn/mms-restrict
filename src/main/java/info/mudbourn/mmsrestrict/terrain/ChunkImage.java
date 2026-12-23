package info.mudbourn.mmsrestrict.terrain;

import info.mudbourn.mmsrestrict.mixin.terrain.SerializableChunkDataInvoker;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.shorts.ShortList;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

record ChunkImage(
    ChunkPos pos,
    LevelChunkSection[] sections,
    Map<BlockPos, CompoundTag> blockEntities,
    List<CompoundTag> entities,
    ChunkAccess.PackedTicks ticks,
    Map<Structure, StructureStart> starts,
    Map<Structure, LongSet> references,
    ShortList[] postProcessing,
    long inhabitedTime
) {

    static final String ENTITIES = "mms_entities";

    static ChunkImage of(
        ServerLevel level,
        ProtoChunk chunk
    ) {
        Map<BlockPos, CompoundTag> blockEntities = new HashMap<>();

        for (BlockPos pos : chunk.getBlockEntitiesPos()) {
            CompoundTag tag = chunk.getBlockEntityNbtForSaving(
                pos,
                level.registryAccess()
            );

            if (tag != null) {
                blockEntities.put(
                    pos.immutable(),
                    tag
                );
            }
        }

        return new ChunkImage(
            chunk.getPos(),
            chunk.getSections(),
            blockEntities,
            List.copyOf(chunk.getEntities()),
            chunk.getTicksForSerialization(0L),
            Map.copyOf(chunk.getAllStarts()),
            Map.copyOf(chunk.getAllReferences()),
            chunk.getPostProcessing(),
            0L
        );
    }

    static ChunkImage read(
        ServerLevel level,
        ChunkPos pos,
        CompoundTag tag
    ) {
        SerializableChunkData data = SerializableChunkData.parse(
            level,
            level.palettedContainerFactory(),
            tag
        );

        LevelChunkSection[] sections = new LevelChunkSection[level.getSectionsCount()];

        for (SerializableChunkData.SectionData section : data.sectionData()) {
            int index = level.getSectionIndexFromSectionY(section.y());

            if (section.chunkSection() != null && index >= 0 && index < sections.length) {
                sections[index] = section.chunkSection();
            }
        }

        Map<BlockPos, CompoundTag> blockEntities = new HashMap<>();

        for (CompoundTag blockEntity : data.blockEntities()) {
            blockEntities.put(
                new BlockPos(
                    blockEntity.getIntOr(
                        "x",
                        0
                    ),
                    blockEntity.getIntOr(
                        "y",
                        0
                    ),
                    blockEntity.getIntOr(
                        "z",
                        0
                    )
                ),
                blockEntity
            );
        }

        return new ChunkImage(
            pos,
            sections,
            blockEntities,
            tag.getListOrEmpty(ENTITIES).compoundStream().toList(),
            data.packedTicks(),
            SerializableChunkDataInvoker.mmsRestrict$unpackStarts(
                StructurePieceSerializationContext.fromLevel(level),
                data.structureData(),
                level.getSeed()
            ),
            SerializableChunkDataInvoker.mmsRestrict$unpackReferences(
                level.registryAccess(),
                pos,
                data.structureData()
            ),
            data.postProcessingSections(),
            data.inhabitedTime()
        );
    }
}
