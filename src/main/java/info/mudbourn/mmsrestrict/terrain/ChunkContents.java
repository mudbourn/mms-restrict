package info.mudbourn.mmsrestrict.terrain;

import com.mojang.logging.LogUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;

final class ChunkContents {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static final int VERTICAL_MARGIN = 256;

    private ChunkContents() {
    }

    static List<Entity> entities(
        ServerLevel level,
        ChunkPos pos
    ) {
        AABB area = new AABB(
            pos.getMinBlockX(),
            level.getMinY() - VERTICAL_MARGIN,
            pos.getMinBlockZ(),
            pos.getMaxBlockX() + 1,
            level.getMaxY() + VERTICAL_MARGIN,
            pos.getMaxBlockZ() + 1
        );

        return level.getEntities(
            (Entity) null,
            area.inflate(
                8,
                0,
                8
            ),
            entity -> !entity.isPassenger()
                && entity.chunkPosition().equals(pos)
                && entity.getSelfAndPassengers().noneMatch(Player.class::isInstance)
        );
    }

    static List<CompoundTag> save(
        ServerLevel level,
        ChunkPos pos
    ) {
        List<CompoundTag> tags = new ArrayList<>();

        try (ProblemReporter.ScopedCollector problems = new ProblemReporter.ScopedCollector(LOGGER)) {
            for (Entity entity : entities(
                level,
                pos
            )) {
                TagValueOutput output = TagValueOutput.createWithContext(
                    problems,
                    level.registryAccess()
                );

                if (entity.save(output)) {
                    tags.add(output.buildResult());
                }
            }
        }

        return tags;
    }

    static void clear(
        ServerLevel level,
        ChunkPos pos
    ) {
        for (Entity root : entities(
            level,
            pos
        )) {
            for (Entity entity : root.getSelfAndPassengers().toList()) {
                if (entity instanceof Villager villager) {
                    villager.releasePoi(MemoryModuleType.HOME);

                    villager.releasePoi(MemoryModuleType.JOB_SITE);

                    villager.releasePoi(MemoryModuleType.POTENTIAL_JOB_SITE);

                    villager.releasePoi(MemoryModuleType.MEETING_POINT);
                }

                entity.discard();
            }
        }
    }

    static void load(
        ServerLevel level,
        List<CompoundTag> tags
    ) {
        try (ProblemReporter.ScopedCollector problems = new ProblemReporter.ScopedCollector(LOGGER)) {
            EntityType.loadEntitiesRecursive(
                TagValueInput.create(
                    problems,
                    level.registryAccess(),
                    tags
                ),
                level,
                EntitySpawnReason.LOAD
            )
                .toList()
                .stream()
                .filter(entity -> !entity.isPassenger())
                .forEach(level::tryAddFreshEntityWithPassengers);
        }
    }
}
