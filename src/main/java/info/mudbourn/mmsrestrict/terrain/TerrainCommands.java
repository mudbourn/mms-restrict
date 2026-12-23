package info.mudbourn.mmsrestrict.terrain;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.coordinates.ColumnPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

public final class TerrainCommands {

    private static final int DEFAULT_RADIUS = 256;

    private static final int MAX_RADIUS = 1024;

    private static final int MAX_CHUNKS = 1024;

    private TerrainCommands() {
    }

    public static ArgumentBuilder<CommandSourceStack, ?> biome(CommandBuildContext buildContext) {
        return Commands.literal("biome")
            .then(Commands.literal("preview")
                .then(Commands.argument(
                    "pos",
                    BlockPosArgument.blockPos()
                )
                    .executes(context -> biome(
                        context,
                        false,
                        DEFAULT_RADIUS
                    ))
                    .then(Commands.argument(
                        "radius",
                        IntegerArgumentType.integer(
                            1,
                            MAX_RADIUS
                        )
                    )
                        .executes(context -> biome(
                            context,
                            false,
                            radius(context)
                        )))))
            .then(Commands.literal("replace")
                .then(Commands.argument(
                    "pos",
                    BlockPosArgument.blockPos()
                )
                    .then(Commands.argument(
                        "biome",
                        ResourceArgument.resource(
                            buildContext,
                            Registries.BIOME
                        )
                    )
                        .executes(context -> biome(
                            context,
                            true,
                            DEFAULT_RADIUS
                        ))
                        .then(Commands.argument(
                            "radius",
                            IntegerArgumentType.integer(
                                1,
                                MAX_RADIUS
                            )
                        )
                            .executes(context -> biome(
                                context,
                                true,
                                radius(context)
                            ))))));
    }

    public static ArgumentBuilder<CommandSourceStack, ?> chunks() {
        return Commands.literal("chunks")
            .then(chunkAction(
                "preview",
                true
            ))
            .then(chunkAction(
                "rebuild",
                false
            ));
    }

    public static ArgumentBuilder<CommandSourceStack, ?> undo() {
        return Commands.literal("undo").executes(context -> undo(context.getSource()));
    }

    public static ArgumentBuilder<CommandSourceStack, ?> status() {
        return Commands.literal("status").executes(context -> {
            String status = TerrainJobs.status();

            context.getSource().sendSuccess(
                () -> Component.literal(status == null ? "Nothing is running" : status),
                false
            );

            return status == null ? 0 : 1;
        });
    }

    public static ArgumentBuilder<CommandSourceStack, ?> cancel() {
        return Commands.literal("cancel").executes(context -> {
            if (!TerrainJobs.cancel()) {
                context.getSource().sendFailure(Component.literal("Nothing is running"));

                return 0;
            }

            context.getSource().sendSuccess(
                () -> Component.literal("Stopping after the chunks in progress"),
                true
            );

            return 1;
        });
    }

    private static ArgumentBuilder<CommandSourceStack, ?> chunkAction(
        String name,
        boolean preview
    ) {
        return Commands.literal(name)
            .then(chunkOptions(
                Commands.argument(
                    "from",
                    ColumnPosArgument.columnPos()
                ),
                "from",
                preview
            )
                .then(chunkOptions(
                    Commands.argument(
                        "to",
                        ColumnPosArgument.columnPos()
                    ),
                    "to",
                    preview
                )));
    }

    private static <T extends ArgumentBuilder<CommandSourceStack, T>> T chunkOptions(
        T builder,
        String end,
        boolean preview
    ) {
        return builder
            .executes(context -> chunks(
                context,
                end,
                false,
                false,
                preview
            ))
            .then(Commands.literal("keepbiomes")
                .executes(context -> chunks(
                    context,
                    end,
                    false,
                    true,
                    preview
                )))
            .then(Commands.literal("blend")
                .executes(context -> chunks(
                    context,
                    end,
                    true,
                    false,
                    preview
                ))
                .then(Commands.literal("keepbiomes")
                    .executes(context -> chunks(
                        context,
                        end,
                        true,
                        true,
                        preview
                    ))));
    }

    private static int radius(CommandContext<CommandSourceStack> context) {
        return IntegerArgumentType.getInteger(
            context,
            "radius"
        );
    }

    private static int biome(
        CommandContext<CommandSourceStack> context,
        boolean replace,
        int radius
    ) throws CommandSyntaxException {
        ServerLevel level = context.getSource().getLevel();

        BlockPos pos = BlockPosArgument.getLoadedBlockPos(
            context,
            "pos"
        );

        Holder<Biome> source = level.getChunkAt(pos).getNoiseBiome(
            QuartPos.fromBlock(pos.getX()),
            QuartPos.fromBlock(pos.getY()),
            QuartPos.fromBlock(pos.getZ())
        );

        Holder<Biome> target = replace
            ? ResourceArgument.getResource(
                context,
                "biome",
                Registries.BIOME
            )
            : null;

        if (source.equals(target)) {
            context.getSource().sendFailure(Component.literal("The biome there is already " + source.getRegisteredName()));

            return 0;
        }

        return TerrainJobs.start(
            context.getSource(),
            new BiomeFindJob(
                level,
                pos,
                radius,
                source,
                target
            )
        ) ? 1 : 0;
    }

    private static int chunks(
        CommandContext<CommandSourceStack> context,
        String end,
        boolean blend,
        boolean keepBiomes,
        boolean preview
    ) {
        ChunkPos from = chunk(
            context,
            "from"
        );

        ChunkPos to = chunk(
            context,
            end
        );

        long count = (Math.abs((long) from.x() - to.x()) + 1) * (Math.abs((long) from.z() - to.z()) + 1);

        if (count > MAX_CHUNKS) {
            context.getSource().sendFailure(Component.literal("That is " + count + " chunks. The most for one job is " + MAX_CHUNKS));

            return 0;
        }

        List<ChunkPos> chunks = ChunkPos.rangeClosed(
            from,
            to
        ).toList();

        return TerrainJobs.start(
            context.getSource(),
            new RebuildJob(
                context.getSource().getLevel(),
                chunks,
                blend,
                keepBiomes,
                preview
            )
        ) ? chunks.size() : 0;
    }

    private static ChunkPos chunk(
        CommandContext<CommandSourceStack> context,
        String name
    ) {
        ColumnPos column = ColumnPosArgument.getColumnPos(
            context,
            name
        );

        return column.toChunkPos();
    }

    private static int undo(CommandSourceStack source) {
        if (TerrainJobs.status() != null) {
            source.sendFailure(Component.literal("Already running. " + TerrainJobs.status()));

            return 0;
        }

        try {
            Optional<UndoStore.Entry> entry = UndoStore.latest(source.getServer());

            if (entry.isEmpty()) {
                source.sendFailure(Component.literal("There is nothing to undo"));

                return 0;
            }

            Optional<ServerLevel> level = entry.get().level(source.getServer());

            if (level.isEmpty()) {
                source.sendFailure(Component.literal("The dimension of \"" + entry.get().label() + "\" is gone"));

                return 0;
            }

            return TerrainJobs.start(
                source,
                new UndoJob(
                    level.get(),
                    entry.get(),
                    entry.get().chunks()
                )
            ) ? 1 : 0;
        } catch (IOException e) {
            source.sendFailure(Component.literal("Undo data is not readable: " + e.getMessage()));

            return 0;
        }
    }
}
