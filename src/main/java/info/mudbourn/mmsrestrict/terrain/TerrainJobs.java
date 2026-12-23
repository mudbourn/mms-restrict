package info.mudbourn.mmsrestrict.terrain;

import com.mojang.logging.LogUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

public final class TerrainJobs {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static final long BUDGET_NANOS = TimeUnit.MILLISECONDS.toNanos(10);

    private static ExecutorService worker;

    private static TerrainJob job;

    private static CommandSourceStack source;

    private TerrainJobs() {
    }

    public static void register() {
        ChunkHold.register();

        ServerLifecycleEvents.SERVER_STARTING.register(server -> worker = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("mms-restrict terrain").factory()
        ));

        ServerTickEvents.END_SERVER_TICK.register(server -> tick());

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> stop());
    }

    static <T> CompletableFuture<T> background(Supplier<T> work) {
        return CompletableFuture.supplyAsync(
            work,
            worker
        );
    }

    static boolean start(
        CommandSourceStack from,
        TerrainJob next
    ) {
        if (job != null) {
            from.sendFailure(Component.literal("Already running. " + job.progress()));

            return false;
        }

        job = next;

        source = from;

        report(next.label() + " started");

        return true;
    }

    static String status() {
        return job == null ? null : job.progress();
    }

    static boolean cancel() {
        if (job == null) {
            return false;
        }

        job.cancel();

        return true;
    }

    private static void tick() {
        if (job == null) {
            return;
        }

        long start = System.nanoTime();

        try {
            if (!job.tick(() -> System.nanoTime() - start < BUDGET_NANOS)) {
                return;
            }

            TerrainJob finished = job;

            close();

            report(finished.cancelled ? "Cancelled. " + finished.progress() : finished.result());

            job = finished.next();
        } catch (RuntimeException e) {
            fail(e);
        }
    }

    private static void fail(RuntimeException error) {
        Throwable cause = error.getCause() == null ? error : error.getCause();

        String progress = job == null ? "Terrain job" : job.progress();

        close();

        LOGGER.error(
            "Terrain job failed",
            error
        );

        source.sendFailure(Component.literal("Failed: " + cause.getMessage() + ". " + progress));
    }

    private static void stop() {
        if (job != null) {
            job.cancel();

            try {
                job.finishStarted();
            } catch (RuntimeException e) {
                LOGGER.error(
                    "Terrain job failed while the server was stopping",
                    e
                );
            }

            close();
        }

        worker.shutdown();

        try {
            if (!worker.awaitTermination(
                1,
                TimeUnit.MINUTES
            )) {
                LOGGER.error("Undo data was still being written when the server stopped");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void close() {
        if (job != null) {
            job.close();

            job = null;
        }
    }

    private static void report(String message) {
        LOGGER.info(message);

        source.sendSuccess(
            () -> Component.literal(message),
            false
        );
    }
}
