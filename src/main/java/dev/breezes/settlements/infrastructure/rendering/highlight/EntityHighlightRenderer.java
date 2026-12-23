package dev.breezes.settlements.infrastructure.rendering.highlight;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.breezes.settlements.di.ClientScope;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.annotations.stylistic.VisibleForTesting;
import dev.breezes.settlements.shared.util.ArgbColorUtil;
import jakarta.inject.Inject;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.util.Mth;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;

/**
 * Drives every {@link EntityHighlightProvider} from {@link RenderLevelStageEvent.Stage#AFTER_ENTITIES} and
 * draws their contributions into the outline buffer.
 * <p>
 * This stage fires after vanilla's own entity render loop but before it flushes the outline buffer and
 * decides whether to run the outline shader for the frame — see {@link OutlineOnlyBufferSource} for why the
 * buffer handed to the entity renderer is wrapped rather than passed through directly.
 */
@ClientSide
@ClientScope
public final class EntityHighlightRenderer {

    /**
     * Each highlighted entity costs a second full model render, so we bound it.
     */
    private static final int MAX_HIGHLIGHTED_ENTITIES = 12;

    private static final Comparator<EntityHighlightProvider> PRECEDENCE = Comparator
            .comparingInt(EntityHighlightProvider::priority)
            .reversed()
            .thenComparing(provider -> provider.getClass().getName());

    private final List<EntityHighlightProvider> orderedProviders;

    @Inject
    EntityHighlightRenderer(Set<EntityHighlightProvider> providers) {
        this.orderedProviders = orderedByPrecedence(providers);
    }

    public void render(@Nonnull RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || orderedProviders.isEmpty()) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }

        EntityHighlightFrame frame = EntityHighlightFrame.builder()
                .localPlayer(minecraft.player)
                .partialTick(event.getPartialTick().getGameTimeDeltaPartialTick(false))
                .frustum(event.getFrustum())
                .aimedAtEntity(minecraft.crosshairPickEntity)
                .build();

        Map<Entity, Contribution> contributions = collectContributions(frame);
        List<Entity> toRender = selectEntitiesToRender(event, frame, contributions);

        // Short circuit when nothing is highlighted
        if (toRender.isEmpty()) {
            return;
        }

        drawOutlines(minecraft, event, toRender, contributions);
        event.getLevelRenderer().requestOutlineEffect();
    }

    /**
     * Providers run in priority order and claim an entity with {@code putIfAbsent}, so the highest-priority
     * provider to contribute a given entity always wins.
     */
    private Map<Entity, Contribution> collectContributions(@Nonnull EntityHighlightFrame frame) {
        Map<Entity, Contribution> contributions = new LinkedHashMap<>();
        for (EntityHighlightProvider provider : orderedProviders) {
            int priority = provider.priority();
            provider.contribute((entity, argbColor) ->
                    contributions.putIfAbsent(entity, new Contribution(argbColor, priority)), frame);
        }

        return contributions;
    }

    @VisibleForTesting
    static List<EntityHighlightProvider> orderedByPrecedence(@Nonnull Collection<EntityHighlightProvider> providers) {
        return providers.stream().sorted(PRECEDENCE).toList();
    }

    private List<Entity> selectEntitiesToRender(@Nonnull RenderLevelStageEvent event,
                                                @Nonnull EntityHighlightFrame frame,
                                                @Nonnull Map<Entity, Contribution> contributions) {
        Frustum frustum = event.getFrustum();
        List<Entity> visible = new ArrayList<>(contributions.size());
        for (Entity entity : contributions.keySet()) {
            // Frustum-only, deliberately: allow seeing a highlighted entity through a wall
            if (frustum.isVisible(entity.getBoundingBox())) {
                visible.add(entity);
            }
        }

        if (visible.size() > MAX_HIGHLIGHTED_ENTITIES) {
            Vec3 cameraPos = event.getCamera().getPosition();
            visible.sort(byAimThenPriorityThenProximity(frame.aimedAtEntity(),
                    entity -> contributions.get(entity).providerPriority(),
                    entity -> entity.distanceToSqr(cameraPos)));
            visible = visible.subList(0, MAX_HIGHLIGHTED_ENTITIES);
        }

        return visible;
    }

    /**
     * Orders what the player is aiming at ahead of every other contribution, then the contributions of higher-priority
     * providers, then the nearest.
     *
     * @param aimedAt what the player is aiming at, or null for nothing
     */
    @VisibleForTesting
    static <T> Comparator<T> byAimThenPriorityThenProximity(@Nullable T aimedAt,
                                                            @Nonnull ToIntFunction<T> providerPriority,
                                                            @Nonnull ToDoubleFunction<T> distanceSquared) {
        return Comparator.comparingInt((T highlighted) -> highlighted == aimedAt ? 0 : 1)
                // Many low-priority outlines near the camera would otherwise crowd out one asked for far away
                .thenComparing(Comparator.comparingInt(providerPriority).reversed())
                .thenComparingDouble(distanceSquared);
    }

    private void drawOutlines(@Nonnull Minecraft minecraft,
                              @Nonnull RenderLevelStageEvent event,
                              @Nonnull List<Entity> entities,
                              @Nonnull Map<Entity, Contribution> contributions) {
        OutlineBufferSource outlineBufferSource = minecraft.renderBuffers().outlineBufferSource();
        MultiBufferSource outlineOnlySource = OutlineOnlyBufferSource.wrapping(outlineBufferSource);
        EntityRenderDispatcher dispatcher = minecraft.getEntityRenderDispatcher();
        PoseStack poseStack = event.getPoseStack();
        DeltaTracker deltaTracker = event.getPartialTick();
        TickRateManager tickRateManager = minecraft.level.tickRateManager();
        Vec3 cameraPos = event.getCamera().getPosition();

        for (Entity entity : entities) {
            int color = contributions.get(entity).argbColor();
            // OutlineBufferSource#getBuffer snapshots this color into a fresh generator at buffer-acquisition
            // time, so it must be set immediately each own render call for resting and hover colors to coexist
            // correctly within the same frame.
            outlineBufferSource.setColor(ArgbColorUtil.red(color), ArgbColorUtil.green(color), ArgbColorUtil.blue(color), ArgbColorUtil.alpha(color));

            // The same per-entity partial tick vanilla's entity pass draws with, so under a tick freeze an entity
            // exempt from it is outlined where it is drawn and both passes share one animation sample
            float partialTick = deltaTracker.getGameTimeDeltaPartialTick(!tickRateManager.isEntityFrozen(entity));
            renderOutlined(entity, cameraPos, partialTick, poseStack, outlineOnlySource, dispatcher);
        }
    }

    private static void renderOutlined(@Nonnull Entity entity,
                                       @Nonnull Vec3 cameraPos,
                                       float partialTick,
                                       @Nonnull PoseStack poseStack,
                                       @Nonnull MultiBufferSource bufferSource,
                                       @Nonnull EntityRenderDispatcher dispatcher) {
        double x = Mth.lerp(partialTick, entity.xOld, entity.getX()) - cameraPos.x;
        double y = Mth.lerp(partialTick, entity.yOld, entity.getY()) - cameraPos.y;
        double z = Mth.lerp(partialTick, entity.zOld, entity.getZ()) - cameraPos.z;
        float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());

        // Renderers draw no body for an invisible entity, which would leave nothing to outline. Only the outline is
        // drawn here, so the entity itself stays unseen
        boolean invisible = entity.isInvisible();
        if (invisible) {
            entity.setInvisible(false);
        }
        try {
            dispatcher.render(entity, x, y, z, yaw, partialTick, poseStack, bufferSource, dispatcher.getPackedLightCoords(entity, partialTick));
        } finally {
            if (invisible) {
                entity.setInvisible(true);
            }
        }
    }

    /**
     * How one entity is outlined, as the provider that claimed it asked.
     */
    private record Contribution(int argbColor, int providerPriority) {
    }

}
