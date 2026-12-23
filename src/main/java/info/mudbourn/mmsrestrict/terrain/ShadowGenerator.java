package info.mudbourn.mmsrestrict.terrain;

import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;

public final class ShadowGenerator {

    static final int BIOME_RADIUS = 1 + step(ChunkStatus.FEATURES).getAccumulatedRadiusOf(ChunkStatus.BIOMES);

    static final int BLEND_RADIUS = BIOME_RADIUS + step(ChunkStatus.BIOMES).getAccumulatedRadiusOf(ChunkStatus.STRUCTURE_STARTS);

    private static final ThreadLocal<ShadowGenerator> ACTIVE = new ThreadLocal<>();

    private final ServerLevel level;

    private final Map<ChunkPos, List<PalettedContainerRO<Holder<Biome>>>> keptBiomes;

    private final Map<ChunkPos, OldChunk> oldChunks;

    private final BooleanSupplier cancelled;

    private final WorldGenContext context;

    private final Map<ChunkPos, ShadowHolder> holders = new HashMap<>();

    ShadowGenerator(
        ServerLevel level,
        Map<ChunkPos, List<PalettedContainerRO<Holder<Biome>>>> keptBiomes,
        Map<ChunkPos, OldChunk> oldChunks,
        BooleanSupplier cancelled
    ) {
        this.level = level;

        this.keptBiomes = keptBiomes;

        this.oldChunks = oldChunks;

        this.cancelled = cancelled;

        this.context = new WorldGenContext(
            level,
            level.getChunkSource().getGenerator(),
            level.getStructureTemplateManager(),
            level.getChunkSource().getLightEngine(),
            level.getServer(),
            pos -> {
            }
        );
    }

    public static boolean isGenerating() {
        return ACTIVE.get() != null;
    }

    public static boolean isBlending() {
        return isGenerating() && !ACTIVE.get().oldChunks.isEmpty();
    }

    private static ChunkStep step(ChunkStatus status) {
        return ChunkPyramid.GENERATION_PYRAMID.getStepTo(status);
    }

    List<ChunkImage> generate(List<ChunkPos> tile) {
        ACTIVE.set(this);

        try {
            for (ChunkStatus status : ChunkStatus.getStatusList()) {
                if (status != ChunkStatus.EMPTY && !status.isAfter(ChunkStatus.FEATURES)) {
                    run(
                        status,
                        tile,
                        1 + step(ChunkStatus.FEATURES).getAccumulatedRadiusOf(status)
                    );
                }
            }

            run(
                ChunkStatus.SPAWN,
                tile,
                0
            );

            return tile.stream().map(pos -> ChunkImage.of(
                level,
                holder(pos).chunk
            )).toList();
        } finally {
            ACTIVE.remove();
        }
    }

    private void run(
        ChunkStatus status,
        List<ChunkPos> tile,
        int radius
    ) {
        int minX = tile.stream().mapToInt(ChunkPos::x).min().orElseThrow() - radius;

        int maxX = tile.stream().mapToInt(ChunkPos::x).max().orElseThrow() + radius;

        int minZ = tile.stream().mapToInt(ChunkPos::z).min().orElseThrow() - radius;

        int maxZ = tile.stream().mapToInt(ChunkPos::z).max().orElseThrow() + radius;

        List<CompletableFuture<?>> running = new ArrayList<>();

        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (cancelled.getAsBoolean()) {
                    throw new CancellationException("cancelled");
                }

                ChunkPos pos = new ChunkPos(
                    x,
                    z
                );

                if (!oldChunks.containsKey(pos)) {
                    running.add(advance(
                        status,
                        pos
                    ));
                }
            }
        }

        CompletableFuture.allOf(running.toArray(CompletableFuture[]::new)).join();
    }

    private CompletableFuture<?> advance(
        ChunkStatus status,
        ChunkPos pos
    ) {
        ProtoChunk chunk = holder(pos).chunk;

        if (status == ChunkStatus.BIOMES && !keptBiomes.isEmpty()) {
            List<PalettedContainerRO<Holder<Biome>>> kept = keptBiomes.get(pos);

            chunk.fillBiomesFromNoise((x, y, z) -> kept.get(chunk.getSectionIndex(QuartPos.toBlock(y))).get(
                x & 3,
                y & 3,
                z & 3
            ));

            chunk.setPersistedStatus(status);

            return CompletableFuture.completedFuture(chunk);
        }

        ChunkStep step = step(status);

        StaticCache2D<GenerationChunkHolder> cache = StaticCache2D.create(
            pos.x(),
            pos.z(),
            step.directDependencies().getRadius(),
            (x, z) -> holder(new ChunkPos(
                x,
                z
            ))
        );

        return step.apply(
            context,
            cache,
            chunk
        );
    }

    private ShadowHolder holder(ChunkPos pos) {
        return holders.computeIfAbsent(
            pos,
            this::createHolder
        );
    }

    private ShadowHolder createHolder(ChunkPos pos) {
        OldChunk old = oldChunks.get(pos);

        if (old != null) {
            return new ShadowHolder(old.toProto(
                level,
                pos
            ));
        }

        return new ShadowHolder(new ProtoChunk(
            pos,
            UpgradeData.EMPTY,
            level,
            level.palettedContainerFactory(),
            null
        ));
    }

    private static final class ShadowHolder extends GenerationChunkHolder {

        private final ProtoChunk chunk;

        private ShadowHolder(ProtoChunk chunk) {
            super(chunk.getPos());

            this.chunk = chunk;
        }

        @Override
        public ChunkAccess getChunkIfPresentUnchecked(ChunkStatus status) {
            return chunk;
        }

        @Override
        protected void addSaveDependency(CompletableFuture<?> sync) {
        }

        @Override
        public int getTicketLevel() {
            return 0;
        }

        @Override
        public int getQueueLevel() {
            return 0;
        }
    }
}
