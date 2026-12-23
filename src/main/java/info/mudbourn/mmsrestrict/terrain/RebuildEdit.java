package info.mudbourn.mmsrestrict.terrain;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.shorts.ShortList;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.slf4j.Logger;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

final class RebuildEdit implements ChunkEdit {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static final int QUIET = Block.UPDATE_CLIENTS
        | Block.UPDATE_KNOWN_SHAPE
        | Block.UPDATE_SUPPRESS_DROPS
        | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS
        | Block.UPDATE_SKIP_ON_PLACE;

    private final ChunkImage image;

    private int section;

    RebuildEdit(ChunkImage image) {
        this.image = image;
    }

    @Override
    public ChunkPos pos() {
        return image.pos();
    }

    @Override
    public Supplier<CompoundTag> snapshot(
        ServerLevel level,
        LevelChunk chunk
    ) {
        SerializableChunkData data = SerializableChunkData.copyOf(
            level,
            chunk
        );

        List<CompoundTag> entities = ChunkContents.save(
            level,
            pos()
        );

        return () -> {
            CompoundTag tag = data.write();

            ListTag list = new ListTag();

            list.addAll(entities);

            tag.put(
                ChunkImage.ENTITIES,
                list
            );

            return tag;
        };
    }

    @Override
    public boolean apply(
        ServerLevel level,
        LevelChunk chunk,
        BooleanSupplier hasTime
    ) {
        if (section == 0) {
            clearTicks(level);

            ChunkContents.clear(
                level,
                pos()
            );
        }

        while (section < image.sections().length) {
            applySection(
                level,
                chunk,
                section
            );

            section++;

            if (!hasTime.getAsBoolean()) {
                return false;
            }
        }

        applyBlockEntities(
            level,
            chunk
        );

        BiomeEdit.set(
            level,
            chunk,
            (index, cell, current) -> image.sections()[index] == null
                ? current
                : image.sections()[index].getNoiseBiome(
                    cell & 3,
                    cell >> 4,
                    cell >> 2 & 3
                )
        );

        chunk.setAllStarts(image.starts());

        chunk.setAllReferences(image.references());

        level.onStructureStartsAvailable(chunk);

        chunk.setInhabitedTime(image.inhabitedTime());

        return true;
    }

    @Override
    public void finish(
        ServerLevel level,
        LevelChunk chunk
    ) {
        ShortList[] postProcessing = image.postProcessing();

        for (int index = 0; index < postProcessing.length; index++) {
            if (postProcessing[index] != null && !postProcessing[index].isEmpty()) {
                chunk.addPackedPostProcess(
                    postProcessing[index],
                    index
                );
            }
        }

        chunk.postProcessGeneration(level);

        long gameTime = level.getGameTime();

        image.ticks().blocks().forEach(tick -> level.getBlockTicks().schedule(tick.unpack(
            gameTime,
            level.nextSubTickCount()
        )));

        image.ticks().fluids().forEach(tick -> level.getFluidTicks().schedule(tick.unpack(
            gameTime,
            level.nextSubTickCount()
        )));

        ChunkContents.load(
            level,
            image.entities()
        );

        chunk.markUnsaved();
    }

    private void clearTicks(ServerLevel level) {
        BoundingBox area = new BoundingBox(
            pos().getMinBlockX(),
            level.getMinY(),
            pos().getMinBlockZ(),
            pos().getMaxBlockX(),
            level.getMaxY(),
            pos().getMaxBlockZ()
        );

        level.getBlockTicks().clearArea(area);

        level.getFluidTicks().clearArea(area);
    }

    private void applySection(
        ServerLevel level,
        LevelChunk chunk,
        int index
    ) {
        LevelChunkSection wanted = image.sections()[index];

        LevelChunkSection live = chunk.getSection(index);

        if (wanted == null || wanted.hasOnlyAir() && live.hasOnlyAir()) {
            return;
        }

        int minY = chunk.getSectionYFromSectionIndex(index) << 4;

        for (int cell = 0; cell < 4096; cell++) {
            int x = cell & 15;

            int z = cell >> 4 & 15;

            int y = cell >> 8;

            BlockState state = wanted.getBlockState(
                x,
                y,
                z
            );

            if (state != live.getBlockState(
                x,
                y,
                z
            )) {
                level.setBlock(
                    pos().getBlockAt(
                        x,
                        minY + y,
                        z
                    ),
                    state,
                    QUIET
                );
            }
        }
    }

    private void applyBlockEntities(
        ServerLevel level,
        LevelChunk chunk
    ) {
        for (BlockPos pos : List.copyOf(chunk.getBlockEntitiesPos())) {
            chunk.removeBlockEntity(pos);
        }

        chunk.findBlocks(
            state -> state.hasBlockEntity(),
            (pos, state) -> {
                BlockPos fixed = pos.immutable();

                BlockEntity blockEntity = load(
                    level,
                    fixed,
                    state
                );

                if (blockEntity != null) {
                    chunk.addAndRegisterBlockEntity(blockEntity);

                    level.getChunkSource().blockChanged(fixed);
                }
            }
        );
    }

    private BlockEntity load(
        ServerLevel level,
        BlockPos pos,
        BlockState state
    ) {
        CompoundTag tag = image.blockEntities().get(pos);

        if (tag != null && !"DUMMY".equals(tag.getStringOr(
            "id",
            ""
        ))) {
            BlockEntity loaded = BlockEntity.loadStatic(
                pos,
                state,
                tag,
                level.registryAccess()
            );

            if (loaded != null) {
                return loaded;
            }

            LOGGER.warn(
                "Block entity at {} could not be read, placing an empty one",
                pos
            );
        }

        return ((EntityBlock) state.getBlock()).newBlockEntity(
            pos,
            state
        );
    }
}
