package info.mudbourn.mmsrestrict.terrain;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.PalettedContainerRO;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

final class RebuildJob extends TileJob {

    private final Set<ChunkPos> area;

    private final boolean blend;

    private final boolean keepBiomes;

    private final RebuildTally tally;

    RebuildJob(
        ServerLevel level,
        List<ChunkPos> chunks,
        boolean blend,
        boolean keepBiomes,
        boolean preview
    ) {
        super(
            level,
            blend ? ShadowGenerator.BLEND_RADIUS : ShadowGenerator.BIOME_RADIUS,
            chunks,
            !preview
        );

        this.area = Set.copyOf(chunks);

        this.blend = blend;

        this.keepBiomes = keepBiomes;

        this.tally = preview ? new RebuildTally() : null;
    }

    @Override
    String label() {
        return (tally == null ? "Rebuild of " : "Rebuild preview of ") + area.size() + " chunks";
    }

    @Override
    String result() {
        if (tally != null) {
            return "Rebuilding " + chunksDone + " chunks would change " + tally.describe();
        }

        return "Rebuilt " + chunksDone + " chunks. Use /mmsrestrict undo to put them back";
    }

    @Override
    CompletableFuture<List<ChunkEdit>> prepare(List<ChunkPos> tile) {
        Map<ChunkPos, List<PalettedContainerRO<Holder<Biome>>>> kept = keepBiomes ? liveBiomes(tile) : Map.of();

        ShadowGenerator generator = new ShadowGenerator(
            level,
            kept,
            blend ? oldChunks(tile) : Map.of(),
            () -> cancelled
        );

        return TerrainJobs.background(() -> generator.generate(tile).stream()
            .<ChunkEdit>map(image -> tally == null ? new RebuildEdit(image) : preview(image))
            .toList());
    }

    private PreviewEdit preview(ChunkImage image) {
        return new PreviewEdit(
            image,
            area,
            tally
        );
    }

    private Map<ChunkPos, OldChunk> oldChunks(List<ChunkPos> tile) {
        Map<ChunkPos, OldChunk> old = new HashMap<>();

        tile.stream()
            .flatMap(pos -> ChunkPos.rangeClosed(
                pos,
                ShadowGenerator.BLEND_RADIUS
            ))
            .distinct()
            .filter(pos -> !area.contains(pos))
            .forEach(pos -> old.put(
                pos,
                OldChunk.of(
                    hold.chunk(pos),
                    bordersArea(pos)
                )
            ));

        return old;
    }

    private boolean bordersArea(ChunkPos pos) {
        return ChunkPos.rangeClosed(
            pos,
            1
        ).anyMatch(area::contains);
    }

    private Map<ChunkPos, List<PalettedContainerRO<Holder<Biome>>>> liveBiomes(List<ChunkPos> tile) {
        Map<ChunkPos, List<PalettedContainerRO<Holder<Biome>>>> biomes = new HashMap<>();

        for (ChunkPos pos : tile) {
            ChunkPos.rangeClosed(
                pos,
                ShadowGenerator.BIOME_RADIUS
            )
                .forEach(near -> biomes.computeIfAbsent(
                    near,
                    key -> BiomeEdit.copy(hold.chunk(key))
                ));
        }

        return biomes;
    }
}
