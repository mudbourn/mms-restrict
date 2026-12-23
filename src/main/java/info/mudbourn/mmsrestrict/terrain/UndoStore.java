package info.mudbourn.mmsrestrict.terrain;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import org.apache.commons.io.FileUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

final class UndoStore {

    private static final int KEPT = 10;

    private static final String JOB_FILE = "job.nbt";

    private UndoStore() {
    }

    record Entry(
        Path folder,
        CompoundTag job
    ) {

        String label() {
            return job.getStringOr(
                "label",
                "unnamed job"
            );
        }

        Optional<ServerLevel> level(MinecraftServer server) {
            return job.read(
                "dimension",
                Level.RESOURCE_KEY_CODEC
            ).map(server::getLevel);
        }

        void write(
            ChunkPos pos,
            CompoundTag tag
        ) {
            try {
                NbtIo.writeCompressed(
                    tag,
                    file(pos)
                );
            } catch (IOException e) {
                throw new UncheckedIOException(
                    "undo data for chunk " + pos + " was not saved",
                    e
                );
            }
        }

        CompoundTag read(ChunkPos pos) {
            try {
                return NbtIo.readCompressed(
                    file(pos),
                    NbtAccounter.unlimitedHeap()
                );
            } catch (IOException e) {
                throw new UncheckedIOException(
                    "undo data for chunk " + pos + " is not readable",
                    e
                );
            }
        }

        List<ChunkPos> chunks() throws IOException {
            try (Stream<Path> files = Files.list(folder)) {
                return files
                    .map(file -> file.getFileName().toString().split("\\."))
                    .filter(parts -> parts.length == 3)
                    .map(parts -> new ChunkPos(
                        Integer.parseInt(parts[0]),
                        Integer.parseInt(parts[1])
                    ))
                    .toList();
            }
        }

        void delete() {
            try {
                FileUtils.deleteDirectory(folder.toFile());
            } catch (IOException e) {
                throw new UncheckedIOException(
                    "undo folder " + folder + " was not deleted",
                    e
                );
            }
        }

        private Path file(ChunkPos pos) {
            return folder.resolve(pos.x() + "." + pos.z() + ".nbt");
        }
    }

    static Entry create(
        ServerLevel level,
        String label
    ) {
        CompoundTag job = new CompoundTag();

        job.putString(
            "label",
            label
        );

        job.store(
            "dimension",
            Level.RESOURCE_KEY_CODEC,
            level.dimension()
        );

        try {
            List<Path> folders = folders(level.getServer());

            for (Path old : folders.subList(
                0,
                Math.max(
                    0,
                    folders.size() - KEPT + 1
                )
            )) {
                FileUtils.deleteDirectory(old.toFile());
            }

            int last = folders.isEmpty() ? 0 : Integer.parseInt(folders.getLast().getFileName().toString());

            Path folder = Files.createDirectories(root(level.getServer()).resolve("%06d".formatted(last + 1)));

            NbtIo.writeCompressed(
                job,
                folder.resolve(JOB_FILE)
            );

            return new Entry(
                folder,
                job
            );
        } catch (IOException e) {
            throw new UncheckedIOException(
                "the undo folder could not be written",
                e
            );
        }
    }

    static Optional<Entry> latest(MinecraftServer server) throws IOException {
        List<Path> folders = folders(server);

        if (folders.isEmpty()) {
            return Optional.empty();
        }

        Path folder = folders.getLast();

        return Optional.of(new Entry(
            folder,
            NbtIo.readCompressed(
                folder.resolve(JOB_FILE),
                NbtAccounter.unlimitedHeap()
            )
        ));
    }

    private static Path root(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("mms-restrict").resolve("undo");
    }

    private static List<Path> folders(MinecraftServer server) throws IOException {
        Path root = root(server);

        if (!Files.isDirectory(root)) {
            return List.of();
        }

        try (Stream<Path> files = Files.list(root)) {
            return new ArrayList<>(files.filter(file -> file.getFileName().toString().matches("\\d{6}")).sorted().toList());
        }
    }
}
