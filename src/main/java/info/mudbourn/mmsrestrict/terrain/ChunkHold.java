package info.mudbourn.mmsrestrict.terrain;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class ChunkHold {

    private static final TicketType TICKET = new TicketType(
        TicketType.NO_TIMEOUT,
        TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE
    );

    private final ServerLevel level;

    private final int radius;

    private final Set<ChunkPos> held = new LinkedHashSet<>();

    ChunkHold(
        ServerLevel level,
        int radius
    ) {
        this.level = level;

        this.radius = radius;
    }

    static void register() {
        Registry.register(
            BuiltInRegistries.TICKET_TYPE,
            Identifier.fromNamespaceAndPath(
                "mms_restrict",
                "terrain"
            ),
            TICKET
        );
    }

    int size() {
        return held.size();
    }

    List<ChunkPos> positions() {
        return List.copyOf(held);
    }

    boolean add(ChunkPos pos) {
        if (!held.add(pos)) {
            return false;
        }

        level.getChunkSource().addTicketWithRadius(
            TICKET,
            pos,
            radius
        );

        return true;
    }

    void release(ChunkPos pos) {
        if (held.remove(pos)) {
            level.getChunkSource().removeTicketWithRadius(
                TICKET,
                pos,
                radius
            );
        }
    }

    void releaseAll() {
        positions().forEach(this::release);
    }

    LevelChunk chunk(ChunkPos pos) {
        return level.getChunkSource().getChunkNow(
            pos.x(),
            pos.z()
        );
    }

    boolean ready(ChunkPos pos) {
        for (int x = pos.x() - radius; x <= pos.x() + radius; x++) {
            for (int z = pos.z() - radius; z <= pos.z() + radius; z++) {
                if (level.getChunkSource().getChunkNow(
                    x,
                    z
                ) == null) {
                    return false;
                }
            }
        }

        return radius == 0 || level.areEntitiesLoaded(pos.pack());
    }
}
