package dev.breezes.settlements.presentation.commands;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import dev.breezes.settlements.application.ai.dialogue.Occasion;
import dev.breezes.settlements.application.ai.inference.InferenceCapability;
import dev.breezes.settlements.application.ai.inference.InferenceTransport;
import dev.breezes.settlements.application.ai.inference.monologue.MonologueBatchRequest;
import dev.breezes.settlements.application.ai.inference.monologue.MonologueRequestAssembler;
import dev.breezes.settlements.application.ai.inference.persona.PersonaBatchRequest;
import dev.breezes.settlements.application.ai.inference.persona.PersonaRequestAssembler;
import dev.breezes.settlements.application.ai.inference.persona.PersonaVillagerRequest;
import dev.breezes.settlements.application.ai.memory.SensedSiteReader;
import dev.breezes.settlements.bootstrap.registry.entities.EntityRegistry;
import dev.breezes.settlements.di.ServerComponent;
import dev.breezes.settlements.di.SettlementsDagger;
import dev.breezes.settlements.domain.ai.memory.MemoryType;
import dev.breezes.settlements.domain.ai.memory.MemoryTypeRegistry;
import dev.breezes.settlements.domain.ai.memory.SensedSites;
import dev.breezes.settlements.domain.ai.memory.SiteCoord;
import dev.breezes.settlements.domain.entities.ISettlementsVillager;
import dev.breezes.settlements.domain.generation.building.BuildingRegistry;
import dev.breezes.settlements.domain.personality.PersonalityStatus;
import dev.breezes.settlements.domain.personality.VillagerPersonality;
import dev.breezes.settlements.domain.settlement.model.Settlement;
import dev.breezes.settlements.domain.settlement.model.SettlementBounds;
import dev.breezes.settlements.domain.world.ChunkPosition;
import dev.breezes.settlements.infrastructure.minecraft.attachments.VillagerPersonalityAttachment;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.minecraft.worldgen.pieces.SettlementBuildingPiece;
import dev.breezes.settlements.infrastructure.minecraft.worldgen.pieces.SettlementRoadPiece;
import dev.breezes.settlements.infrastructure.network.features.debug.packet.ClientBoundSettlementDebugPacket;
import dev.breezes.settlements.shared.util.VillagerRaycastUtil;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nonnull;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IntSummaryStatistics;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public class TestCommand {

    private static final String ARG_OCCASION = "occasion";
    private static final String OCCASION_ARG_ALL = "all";
    private static final Gson PRETTY_GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int SETTLEMENT_DEBUG_MIN_Y_OFFSET = -5;
    private static final int SETTLEMENT_DEBUG_MAX_Y_OFFSET = 30;
    private static final DateTimeFormatter GENERATION_TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("stest")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("info").executes(TestCommand::settlementInfo))
                .then(Commands.literal("memory").executes(TestCommand::dumpMemories))
                .then(buildMonologueCommand())
                .then(buildPersonaCommand()));
    }

    /**
     * Draws the generation debug overlay of the settlement structure at the player's position.
     */
    private static int settlementInfo(CommandContext<CommandSourceStack> context) {
        if (!(context.getSource().getEntity() instanceof ServerPlayer player)) {
            context.getSource().sendFailure(Component.literal("Only players can use this command."));
            return 0;
        }

        ServerComponent server = SettlementsDagger.serverOrThrow();
        Optional<Settlement> settlement = server.settlementQueryService()
                .getSettlementAt(player.serverLevel(), player.blockPosition());
        if (settlement.isEmpty()) {
            context.getSource().sendFailure(Component.literal("You are not standing in a settlement."));
            return 0;
        }
        Optional<StructureStart> structureStart = server.settlementStructureLocator()
                .locate(player.serverLevel(), player.blockPosition());
        if (structureStart.isEmpty()) {
            context.getSource().sendFailure(Component.literal("No piece of a generated settlement structure holds "
                    + "your position, so there is no overlay to draw."));
            return 0;
        }

        sendSettlementDebugOverlay(player, settlement.get().bounds(), structureStart.get());
        context.getSource().sendSuccess(() -> Component.literal(
                "Drawing the generation debug overlay. /settlements here describes the settlement."), false);
        return Command.SINGLE_SUCCESS;
    }

    private static void sendSettlementDebugOverlay(@Nonnull ServerPlayer player,
                                                   @Nonnull SettlementBounds bounds,
                                                   @Nonnull StructureStart structureStart) {
        BuildingRegistry buildingRegistry = SettlementsDagger.component().buildingDefinitionDataManager();
        List<StructurePiece> pieces = structureStart.getPieces();
        List<ClientBoundSettlementDebugPacket.BuildingBox> buildings = pieces.stream()
                .filter(SettlementBuildingPiece.class::isInstance)
                .map(SettlementBuildingPiece.class::cast)
                .map(piece -> new ClientBoundSettlementDebugPacket.BuildingBox(
                        piece.getBoundingBox(),
                        buildingRegistry.displayNameFor(piece.getBuildingDefinitionId())))
                .toList();
        List<ClientBoundSettlementDebugPacket.RoadBox> roads = pieces.stream()
                .filter(SettlementRoadPiece.class::isInstance)
                .map(SettlementRoadPiece.class::cast)
                .map(piece -> new ClientBoundSettlementDebugPacket.RoadBox(
                        piece.getBoundingBox(),
                        piece.getRoadType(),
                        piece.getStart(),
                        piece.getEnd()))
                .toList();

        // The overlay draws boxes, so the settlement shows as the box that encloses its claimed chunks
        int playerY = player.blockPosition().getY();
        IntSummaryStatistics chunkXs = bounds.chunks().stream().mapToInt(ChunkPosition::x).summaryStatistics();
        IntSummaryStatistics chunkZs = bounds.chunks().stream().mapToInt(ChunkPosition::z).summaryStatistics();
        BoundingBox settlementBox = new BoundingBox(
                SectionPos.sectionToBlockCoord(chunkXs.getMin()),
                playerY + SETTLEMENT_DEBUG_MIN_Y_OFFSET,
                SectionPos.sectionToBlockCoord(chunkZs.getMin()),
                SectionPos.sectionToBlockCoord(chunkXs.getMax(), SectionPos.SECTION_MAX_INDEX),
                playerY + SETTLEMENT_DEBUG_MAX_Y_OFFSET,
                SectionPos.sectionToBlockCoord(chunkZs.getMax(), SectionPos.SECTION_MAX_INDEX));

        PacketDistributor.sendToPlayer(player, new ClientBoundSettlementDebugPacket(settlementBox, buildings, roads));
    }

    private static Optional<ISettlementsVillager> getLookedAtVillager(CommandContext<CommandSourceStack> context) {
        if (!(context.getSource().getEntity() instanceof Player player)) {
            context.getSource().sendFailure(Component.literal("Only players can use this command."));
            return Optional.empty();
        }

        Optional<EntityHitResult> hitResult = VillagerRaycastUtil.raycastVillagerTarget(player, 50);
        if (hitResult.isEmpty() || !(hitResult.get().getEntity() instanceof ISettlementsVillager villager)) {
            player.displayClientMessage(Component.literal("No villager found in range"), true);
            return Optional.empty();
        }

        return Optional.of(villager);
    }

    private static int dumpMemories(CommandContext<CommandSourceStack> context) {
        Optional<ISettlementsVillager> villagerOptional = getLookedAtVillager(context);
        if (villagerOptional.isEmpty()) {
            return 0;
        }
        if (!(villagerOptional.get() instanceof BaseVillager baseVillager)) {
            context.getSource().sendFailure(Component.literal("Targeted entity is not a BaseVillager."));
            return 0;
        }

        CommandSourceStack source = context.getSource();
        source.sendSuccess(() -> Component.literal("[memory] decaying spatial sites for " + baseVillager.getUUID() + ":"), false);

        SensedSiteReader reader = SettlementsDagger.serverOrThrow().sensedSiteReader();
        SensedSites sensedSites = reader.read(baseVillager.getSettlementsBrain());
        for (MemoryType.DecayingSpatialMemoryType type : MemoryTypeRegistry.decayingSpatialTypes()) {
            int count = sensedSites.count(type);
            List<SiteCoord> coords = sensedSites.coords(type);
            String line = "  " + type.identifier() + " = " + count + describeSites(coords);
            source.sendSuccess(() -> Component.literal(line), false);
        }

        return Command.SINGLE_SUCCESS;
    }

    /**
     * Renders up to the first few sites as "(x,y,z)" tuples with a "+N more" suffix when the list
     * is longer. Sites are unordered — the decaying store returns them in store order, not by proximity.
     */
    private static String describeSites(@Nonnull List<SiteCoord> sites) {
        if (sites.isEmpty()) {
            return "";
        }

        int previewCount = Math.min(sites.size(), 5);
        String preview = sites.stream()
                .limit(previewCount)
                .map(coord -> "(" + coord.x() + "," + coord.y() + "," + coord.z() + ")")
                .reduce((a, b) -> a + " " + b)
                .orElse("");

        if (sites.size() > previewCount) {
            return " " + preview + " (+" + (sites.size() - previewCount) + " more)";
        }
        return " " + preview;
    }


    private static LiteralArgumentBuilder<CommandSourceStack> buildMonologueCommand() {
        return Commands.literal("monologue")
                .then(Commands.literal("dump")
                        // No occasion arg → use the villager's current occasion
                        .executes(TestCommand::dumpMonologue)
                        // Optional occasion arg: a specific Occasion name or "all"
                        .then(Commands.argument(ARG_OCCASION, StringArgumentType.word())
                                .suggests(TestCommand::suggestOccasions)
                                .executes(TestCommand::dumpMonologue)));
    }

    private static CompletableFuture<Suggestions> suggestOccasions(
            CommandContext<CommandSourceStack> context,
            SuggestionsBuilder builder) {
        builder.suggest(OCCASION_ARG_ALL);
        for (Occasion occasion : Occasion.values()) {
            builder.suggest(occasion.name().toLowerCase(Locale.ROOT));
        }
        return builder.buildFuture();
    }

    private static int dumpMonologue(CommandContext<CommandSourceStack> context) {
        Optional<ISettlementsVillager> villagerOptional = getLookedAtVillager(context);
        if (villagerOptional.isEmpty()) {
            return 0;
        }

        ISettlementsVillager villager = villagerOptional.get();
        if (!(villager instanceof BaseVillager baseVillager)) {
            context.getSource().sendFailure(Component.literal("Targeted entity is not a BaseVillager."));
            return 0;
        }

        Optional<List<Occasion>> requestedOccasions = resolveRequestedOccasions(context, baseVillager);
        if (requestedOccasions.isEmpty()) {
            // resolveRequestedOccasions already sent the failure message
            return 0;
        }
        List<Occasion> occasions = requestedOccasions.get();

        ServerComponent server = SettlementsDagger.serverOrThrow();
        MonologueRequestAssembler assembler = server.monologueRequestAssembler();
        InferenceTransport transport = server.inferenceTransport();

        MonologueBatchRequest batchRequest = assembler.assembleForVillager(baseVillager, occasions);

        // Use the sweep deadline as a representative budget — it is what a real overnight sweep
        // would send, so the dump fixture is byte-faithful to production behaviour.
        Duration deadline = Duration.ofSeconds(server.monologueCapabilityConfig().requestDeadlineSeconds());
        String compactEnvelope = transport.renderEnvelope(InferenceCapability.MONOLOGUE, UUID.randomUUID(), batchRequest, deadline);

        // Wire body stays compact; only the on-disk fixture is pretty-printed for human inspection.
        String prettyJson = prettyPrint(compactEnvelope);

        Path outputPath = buildMonologueOutputPath();
        try {
            Files.createDirectories(outputPath.getParent());
            Files.writeString(outputPath, prettyJson, StandardCharsets.UTF_8);
        } catch (IOException e) {
            context.getSource().sendFailure(Component.literal("Failed to write monologue dump: " + e.getMessage()));
            return 0;
        }

        int knowledgeStoreSize = baseVillager.getKnowledgeStore().size();
        int occasionCount = batchRequest.getVillagers().getFirst().getBuckets().size();
        String filename = outputPath.getFileName().toString();

        context.getSource().sendSuccess(() -> Component.literal(
                "[monologue dump] villager=" + baseVillager.getUUID()
                        + " | occasions=" + occasions.stream()
                        .map(o -> o.name().toLowerCase(Locale.ROOT))
                        .reduce((a, b) -> a + "," + b)
                        .orElse("none")
                        + " | buckets=" + occasionCount
                        + " | knowledge=" + knowledgeStoreSize
                        + " | file=" + filename), false);
        return Command.SINGLE_SUCCESS;
    }

    /**
     * Resolves the occasions to include in the dump. Returns an empty Optional (after sending a
     * failure message) when the provided occasion string is not a recognized {@link Occasion}.
     */
    private static Optional<List<Occasion>> resolveRequestedOccasions(CommandContext<CommandSourceStack> context,
                                                                      BaseVillager villager) {
        String rawOccasion;
        try {
            rawOccasion = StringArgumentType.getString(context, ARG_OCCASION);
        } catch (IllegalArgumentException ignored) {
            // Argument was omitted — use the villager's live occasion
            return Optional.of(List.of(villager.getCurrentOccasion()));
        }

        if (OCCASION_ARG_ALL.equalsIgnoreCase(rawOccasion)) {
            return Optional.of(List.of(Occasion.values()));
        }

        try {
            return Optional.of(List.of(Occasion.valueOf(rawOccasion.toUpperCase(Locale.ROOT))));
        } catch (IllegalArgumentException e) {
            context.getSource().sendFailure(Component.literal(
                    "Unknown occasion '" + rawOccasion + "'. Use 'all' or one of: "
                            + Arrays.stream(Occasion.values())
                            .map(o -> o.name().toLowerCase(Locale.ROOT))
                            .reduce((a, b) -> a + ", " + b)
                            .orElse("")));
            return Optional.empty();
        }
    }

    private static String prettyPrint(String compactJson) {
        JsonElement element = JsonParser.parseString(compactJson);
        return PRETTY_GSON.toJson(element);
    }

    private static Path buildMonologueOutputPath() {
        Path outputDir = FMLPaths.GAMEDIR.get().resolve("settlements");
        String timestamp = LocalDateTime.now().format(GENERATION_TIMESTAMP_FORMAT);
        return outputDir.resolve("monologue_payload_" + timestamp + ".json");
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildPersonaCommand() {
        return Commands.literal("persona")
                // Dumps the byte-faithful PERSONA envelope for every loaded PENDING villager, without touching any state.
                .then(Commands.literal("dump").executes(TestCommand::dumpPersonaBatch))
                // Resets every loaded villager's persona to PENDING, so the next sweep asks SIS for a new one.
                .then(Commands.literal("clear").executes(TestCommand::clearPersonas));
    }

    private static int dumpPersonaBatch(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        List<BaseVillager> pending = collectLoadedVillagers(source.getServer()).stream()
                .filter(villager -> VillagerPersonalityAttachment.read(villager).status() == PersonalityStatus.PENDING)
                .toList();

        if (pending.isEmpty()) {
            source.sendSuccess(() -> Component.literal("[persona dump] no PENDING villagers currently loaded"), false);
            return Command.SINGLE_SUCCESS;
        }

        ServerComponent server = SettlementsDagger.serverOrThrow();
        PersonaRequestAssembler assembler = server.personaRequestAssembler();
        InferenceTransport transport = server.inferenceTransport();

        // One request holds at most as many villagers as SIS accepts, so a larger dump is cut to the first ones.
        List<PersonaVillagerRequest> villagerRequests = pending.stream()
                .limit(PersonaBatchRequest.MAX_VILLAGERS)
                .map(assembler::assemble)
                .toList();
        PersonaBatchRequest batchRequest = new PersonaBatchRequest(villagerRequests);

        // Use the configured batch deadline as a representative budget — byte-faithful to what the real sweep would send.
        Duration deadline = Duration.ofSeconds(server.personaCapabilityConfig().requestDeadlineSeconds());
        String compactEnvelope = transport.renderEnvelope(InferenceCapability.PERSONA, UUID.randomUUID(), batchRequest, deadline);
        String prettyJson = prettyPrint(compactEnvelope);

        Path outputPath = buildPersonaOutputPath();
        try {
            Files.createDirectories(outputPath.getParent());
            Files.writeString(outputPath, prettyJson, StandardCharsets.UTF_8);
        } catch (IOException e) {
            context.getSource().sendFailure(Component.literal("Failed to write persona dump: " + e.getMessage()));
            return 0;
        }

        String filename = outputPath.getFileName().toString();
        source.sendSuccess(() -> Component.literal(
                "[persona dump] pendingVillagers=" + pending.size() + " | dumped=" + villagerRequests.size() + " | file=" + filename), false);
        return Command.SINGLE_SUCCESS;
    }

    private static int clearPersonas(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        List<BaseVillager> villagers = collectLoadedVillagers(source.getServer());
        for (BaseVillager villager : villagers) {
            VillagerPersonalityAttachment.write(villager, VillagerPersonality.pending());
        }

        source.sendSuccess(() -> Component.literal("[persona clear] reset " + villagers.size() + " loaded villager(s) to PENDING"), true);
        return Command.SINGLE_SUCCESS;
    }

    /**
     * Collects all alive, loaded BaseVillagers across every server level — mirrors the enumeration
     * {@link dev.breezes.settlements.bootstrap.event.PersonaSweepServerEvents} performs each sweep,
     * so this dev command exercises the exact same input the production sweep would see.
     */
    private static List<BaseVillager> collectLoadedVillagers(MinecraftServer server) {
        List<BaseVillager> result = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            result.addAll(level.getEntities(EntityRegistry.BASE_VILLAGER.get(), v -> v.isAlive() && !v.isRemoved()));
        }
        return result;
    }

    private static Path buildPersonaOutputPath() {
        Path outputDir = FMLPaths.GAMEDIR.get().resolve("settlements");
        String timestamp = LocalDateTime.now().format(GENERATION_TIMESTAMP_FORMAT);
        return outputDir.resolve("persona_payload_" + timestamp + ".json");
    }

}
