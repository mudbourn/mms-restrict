package info.mudbourn.mmsrestrict.terrain;

import com.mojang.serialization.Codec;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainerRO;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

record BiomeEdit(
    ChunkPos pos,
    BiomeCells cells
) implements ChunkEdit {

    static final String BIOMES = "mms_biomes";

    interface BiomeCells {

        Holder<Biome> get(
            int sectionIndex,
            int cell,
            Holder<Biome> current
        );
    }

    static BiomeEdit fill(
        ChunkPos pos,
        long[] masks,
        Holder<Biome> source,
        Holder<Biome> target
    ) {
        return new BiomeEdit(
            pos,
            (section, cell, current) -> (masks[section] >>> cell & 1L) != 0 && current.equals(source) ? target : current
        );
    }

    static BiomeEdit read(
        ServerLevel level,
        ChunkPos pos,
        CompoundTag tag
    ) {
        Codec<PalettedContainerRO<Holder<Biome>>> codec = level.palettedContainerFactory().biomeContainerCodec();

        List<PalettedContainerRO<Holder<Biome>>> sections = new ArrayList<>();

        for (CompoundTag section : tag.getListOrEmpty(BIOMES).compoundStream().toList()) {
            sections.add(section.read(
                "biomes",
                codec
            ).orElseThrow());
        }

        return new BiomeEdit(
            pos,
            (section, cell, current) -> sections.get(section).get(
                cell & 3,
                cell >> 4,
                cell >> 2 & 3
            )
        );
    }

    static int cell(
        int quartX,
        int quartY,
        int quartZ
    ) {
        return quartX & 3 | (quartZ & 3) << 2 | (quartY & 3) << 4;
    }

    static List<PalettedContainerRO<Holder<Biome>>> copy(ChunkAccess chunk) {
        List<PalettedContainerRO<Holder<Biome>>> sections = new ArrayList<>();

        for (int index = 0; index < chunk.getSectionsCount(); index++) {
            sections.add(chunk.getSection(index).getBiomes().copy());
        }

        return sections;
    }

    static void set(
        ServerLevel level,
        LevelChunk chunk,
        BiomeCells cells
    ) {
        chunk.fillBiomesFromNoise((x, y, z) -> {
            int section = chunk.getSectionIndex(QuartPos.toBlock(y));

            Holder<Biome> current = chunk.getSection(section).getNoiseBiome(
                x & 3,
                y & 3,
                z & 3
            );

            return cells.get(
                section,
                cell(
                    x,
                    y,
                    z
                ),
                current
            );
        });

        chunk.markUnsaved();

        level.getChunkSource().chunkMap.resendBiomesForChunks(List.of(chunk));
    }

    @Override
    public Supplier<CompoundTag> snapshot(
        ServerLevel level,
        LevelChunk chunk
    ) {
        List<PalettedContainerRO<Holder<Biome>>> sections = copy(chunk);

        Codec<PalettedContainerRO<Holder<Biome>>> codec = level.palettedContainerFactory().biomeContainerCodec();

        return () -> {
            ListTag list = new ListTag();

            for (PalettedContainerRO<Holder<Biome>> section : sections) {
                CompoundTag tag = new CompoundTag();

                tag.store(
                    "biomes",
                    codec,
                    section
                );

                list.add(tag);
            }

            CompoundTag root = new CompoundTag();

            root.put(
                BIOMES,
                list
            );

            return root;
        };
    }

    @Override
    public boolean apply(
        ServerLevel level,
        LevelChunk chunk,
        BooleanSupplier hasTime
    ) {
        set(
            level,
            chunk,
            cells
        );

        return true;
    }
}
