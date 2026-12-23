package info.mudbourn.mmsrestrict.terrain;

import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

record PreviewEdit(
    ChunkImage image,
    Set<ChunkPos> area,
    RebuildTally tally
) implements ChunkEdit {

    @Override
    public ChunkPos pos() {
        return image.pos();
    }

    @Override
    public Supplier<CompoundTag> snapshot(
        ServerLevel level,
        LevelChunk chunk
    ) {
        throw new UnsupportedOperationException("a preview changes nothing");
    }

    @Override
    public boolean apply(
        ServerLevel level,
        LevelChunk chunk,
        BooleanSupplier hasTime
    ) {
        for (int index = 0; index < image.sections().length; index++) {
            LevelChunkSection wanted = image.sections()[index];

            LevelChunkSection live = chunk.getSection(index);

            if (wanted.hasOnlyAir() && live.hasOnlyAir()) {
                continue;
            }

            for (int cell = 0; cell < 4096; cell++) {
                int x = cell & 15;

                int z = cell >> 4 & 15;

                int y = cell >> 8;

                BlockState current = live.getBlockState(
                    x,
                    y,
                    z
                );

                if (wanted.getBlockState(
                    x,
                    y,
                    z
                ) != current) {
                    tally.replace(current);
                }
            }
        }

        tally.blockEntities += chunk.getBlockEntitiesPos().size();

        tally.entities += ChunkContents.entities(
            level,
            pos()
        ).size();

        findCutStructures(
            level,
            chunk.getAllStarts(),
            chunk.getAllReferences()
        );

        findCutStructures(
            level,
            image.starts(),
            image.references()
        );

        return true;
    }

    private void findCutStructures(
        ServerLevel level,
        Map<Structure, StructureStart> starts,
        Map<Structure, LongSet> references
    ) {
        Registry<Structure> registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);

        starts.forEach((structure, start) -> {
            if (start.isValid() && !isInside(start.getBoundingBox())) {
                tally.cutStructures.add(registry.getKey(structure) + " at " + describe(pos()));
            }
        });

        references.forEach((structure, positions) -> positions.forEach(packed -> {
            ChunkPos start = ChunkPos.unpack(packed);

            if (!area.contains(start)) {
                tally.cutStructures.add(registry.getKey(structure) + " at " + describe(start));
            }
        }));
    }

    private boolean isInside(BoundingBox box) {
        return area.contains(ChunkPos.containing(new BlockPos(
            box.minX(),
            0,
            box.minZ()
        )))
            && area.contains(ChunkPos.containing(new BlockPos(
                box.maxX(),
                0,
                box.maxZ()
            )));
    }

    private static String describe(ChunkPos start) {
        return start.getMinBlockX() + " " + start.getMinBlockZ();
    }
}
