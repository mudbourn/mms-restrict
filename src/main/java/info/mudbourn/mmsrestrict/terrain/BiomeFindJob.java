package info.mudbourn.mmsrestrict.terrain;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

final class BiomeFindJob extends TerrainJob {

    private static final int MAX_HELD = 64;

    private final BlockPos center;

    private final int radius;

    private final Holder<Biome> source;

    private final Holder<Biome> target;

    private final Map<ChunkPos, IntArrayList> pending = new LinkedHashMap<>();

    private final Map<ChunkPos, long[]> found = new LinkedHashMap<>();

    private int count;

    private boolean limited;

    BiomeFindJob(
        ServerLevel level,
        BlockPos center,
        int radius,
        Holder<Biome> source,
        Holder<Biome> target
    ) {
        super(
            level,
            0
        );

        this.center = center;

        this.radius = radius;

        this.source = source;

        this.target = target;

        seed(
            ChunkPos.containing(center),
            QuartPos.fromBlock(center.getX()) & 3,
            QuartPos.fromBlock(center.getY() - level.getMinY()),
            QuartPos.fromBlock(center.getZ()) & 3
        );
    }

    @Override
    String label() {
        return "Search for " + source.getRegisteredName();
    }

    @Override
    String progress() {
        return label() + ": " + found.size() + " chunks found, " + pending.size() + " left to check";
    }

    @Override
    String result() {
        if (found.isEmpty()) {
            return "The biome at that position is no longer " + source.getRegisteredName();
        }

        int minX = found.keySet().stream().mapToInt(ChunkPos::getMinBlockX).min().orElseThrow();

        int minZ = found.keySet().stream().mapToInt(ChunkPos::getMinBlockZ).min().orElseThrow();

        int maxX = found.keySet().stream().mapToInt(ChunkPos::getMaxBlockX).max().orElseThrow();

        int maxZ = found.keySet().stream().mapToInt(ChunkPos::getMaxBlockZ).max().orElseThrow();

        String summary = "This patch of %s covers %,d chunks between %d %d and %d %d (%,d biome cells)".formatted(
            source.getRegisteredName(),
            found.size(),
            minX,
            minZ,
            maxX,
            maxZ,
            count
        );

        return limited
            ? summary + ". It reaches the " + radius + " block radius and may continue past it"
            : summary;
    }

    @Override
    TerrainJob next() {
        return target == null || found.isEmpty() || cancelled
            ? null
            : new BiomeReplaceJob(
                level,
                found,
                source,
                target
            );
    }

    @Override
    boolean tick(BooleanSupplier hasTime) {
        boolean progressed = true;

        while (progressed && !pending.isEmpty() && !cancelled && hasTime.getAsBoolean()) {
            progressed = false;

            for (ChunkPos pos : pending.keySet()) {
                if (hold.size() >= MAX_HELD) {
                    break;
                }

                hold.add(pos);
            }

            for (ChunkPos pos : hold.positions()) {
                if (hold.ready(pos)) {
                    spread(
                        hold.chunk(pos),
                        pending.remove(pos)
                    );

                    hold.release(pos);

                    progressed = true;
                }
            }
        }

        return pending.isEmpty() || cancelled;
    }

    private void seed(
        ChunkPos pos,
        int x,
        int y,
        int z
    ) {
        pending.computeIfAbsent(
            pos,
            key -> new IntArrayList()
        ).add(x | z << 2 | y << 4);
    }

    private void spread(
        LevelChunk chunk,
        IntArrayList cells
    ) {
        ChunkPos pos = chunk.getPos();

        int height = chunk.getSectionsCount() * 4;

        while (!cells.isEmpty()) {
            int cell = cells.popInt();

            int x = cell & 3;

            int z = cell >> 2 & 3;

            int y = cell >> 4;

            if (isFound(
                pos,
                cell
            ) || !chunk.getSection(y >> 2).getNoiseBiome(
                x,
                y & 3,
                z
            ).equals(source)) {
                continue;
            }

            found.computeIfAbsent(
                pos,
                key -> new long[chunk.getSectionsCount()]
            )[cell >> 6] |= 1L << (cell & 63);

            count++;

            for (Direction direction : Direction.values()) {
                int nextX = x + direction.getStepX();

                int nextY = y + direction.getStepY();

                int nextZ = z + direction.getStepZ();

                if (nextY < 0 || nextY >= height) {
                    continue;
                }

                if (!inRange(
                    pos.getMinBlockX() + nextX * 4 + 2,
                    pos.getMinBlockZ() + nextZ * 4 + 2
                )) {
                    limited = true;

                    continue;
                }

                int next = nextX & 3 | (nextZ & 3) << 2 | nextY << 4;

                ChunkPos nextPos = new ChunkPos(
                    pos.x() + (nextX >> 2),
                    pos.z() + (nextZ >> 2)
                );

                if (nextPos.equals(pos)) {
                    cells.add(next);
                } else if (!isFound(
                    nextPos,
                    next
                )) {
                    seed(
                        nextPos,
                        nextX & 3,
                        nextY,
                        nextZ & 3
                    );
                }
            }
        }
    }

    private boolean isFound(
        ChunkPos pos,
        int cell
    ) {
        long[] masks = found.get(pos);

        return masks != null && (masks[cell >> 6] >>> (cell & 63) & 1L) != 0;
    }

    private boolean inRange(
        int x,
        int z
    ) {
        long dx = x - center.getX();

        long dz = z - center.getZ();

        return dx * dx + dz * dz <= (long) radius * radius;
    }
}
