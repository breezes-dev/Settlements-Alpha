package dev.breezes.settlements.bootstrap.event;

import dev.breezes.settlements.application.ai.behavior.teardown.BlockTeardownObligation;
import dev.breezes.settlements.application.ai.behavior.teardown.DropLeashObligation;
import dev.breezes.settlements.application.ai.behavior.teardown.TeardownObligation;
import dev.breezes.settlements.application.ai.behavior.teardown.TeardownScope;
import dev.breezes.settlements.bootstrap.registry.attachments.AttachmentRegistry;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.shared.annotations.functional.ServerSide;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Queues cleanup on the server thread when a chunk loads with saved changes or a villager leaves the level with
 * unfinished work. Each level processes its own queue after ticking. A leash saved mid-behavior is removed as soon as
 * its animal joins a level.
 */
@ServerSide
@ServerScope
@NoArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class UnfinishedTeardownServerEvents {

    private final Map<ServerLevel, Set<TeardownObligation>> queuedObligationsByLevel = new HashMap<>();

    @SubscribeEvent
    public void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }

        // Changing a block from here could deadlock chunk loading, so the records wait for a level tick
        List<BlockTeardownObligation> records = event.getChunk().getExistingDataOrNull(AttachmentRegistry.BLOCK_TEARDOWN_RECORDS);
        if (records != null) {
            this.queueObligations(level, records);
        }
    }

    @SubscribeEvent
    public void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel) || !(event.getEntity() instanceof Animal animal)) {
            return;
        }

        UUID villagerId = animal.getExistingDataOrNull(AttachmentRegistry.LEASH_TEARDOWN_RECORD);
        if (villagerId == null) {
            return;
        }

        animal.removeData(AttachmentRegistry.LEASH_TEARDOWN_RECORD);

        // A saved leash knows only its holder's id until the animal's first tick, which would attach it again
        Leashable.LeashData leash = animal.getLeashData();
        if (leash != null
                && leash.delayedLeashInfo != null
                && leash.delayedLeashInfo.left().filter(villagerId::equals).isPresent()) {
            animal.setLeashData(null);
        }
    }

    @SubscribeEvent
    public void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof BaseVillager villager)) {
            return;
        }

        // Leaving doesn't stop the run, and the changed chunk may stay in memory with no second load event
        for (TeardownObligation obligation : villager.getSettlementsBrain().foregroundExecution().openObligations()) {
            if (obligation instanceof DropLeashObligation) {
                // An animal whose leash holder is gone drops a lead item on its next tick, before the queue runs
                TeardownScope.undo(level, obligation);
            } else {
                this.queueObligations(level, List.of(obligation));
            }
        }
    }

    @SubscribeEvent
    public void onLevelTickPost(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Set<TeardownObligation> queued = this.queuedObligationsByLevel.get(level);
        if (queued == null) {
            return;
        }

        // Finish iterating before cleanup can load a chunk or unload a villager and add to this set
        List<TeardownObligation> ready = new ArrayList<>();
        for (Iterator<TeardownObligation> iterator = queued.iterator(); iterator.hasNext(); ) {
            TeardownObligation obligation = iterator.next();
            // A chunk is sent to players only once its neighbors are loaded too, so a block update there loads nothing
            long chunkPos = ChunkPos.asLong(obligation.targetPos());
            boolean chunkAndNeighborsLoaded = level.getChunkSource().chunkMap.getChunkToSend(chunkPos) != null;
            if (chunkAndNeighborsLoaded) {
                iterator.remove();
                ready.add(obligation);
            }
        }
        if (queued.isEmpty()) {
            this.queuedObligationsByLevel.remove(level);
        }

        ready.forEach(obligation -> TeardownScope.undo(level, obligation));
    }

    @SubscribeEvent
    public void onChunkUnload(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }

        // Saved block records return on the next load, and unsaved props disappear with their chunk
        Set<TeardownObligation> queued = this.queuedObligationsByLevel.get(level);
        if (queued != null) {
            ChunkPos unloaded = event.getChunk().getPos();
            queued.removeIf(obligation -> new ChunkPos(obligation.targetPos()).equals(unloaded));
        }
    }

    @SubscribeEvent
    public void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            this.queuedObligationsByLevel.remove(level);
        }
    }

    private void queueObligations(ServerLevel level, Collection<? extends TeardownObligation> obligations) {
        if (!obligations.isEmpty()) {
            this.queuedObligationsByLevel.computeIfAbsent(level, ignored -> new LinkedHashSet<>()).addAll(obligations);
        }
    }

}
