package dev.breezes.settlements.bootstrap.event;

import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.conversion.VillagerConversionUtil;
import dev.breezes.settlements.shared.util.RandomUtil;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.CustomLog;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.ServerLevelAccessor;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Replaces a configurable share of vanilla structure villagers with Settlements villagers, canceling the original
 * spawn after the replacement is accepted. Replacement can run on world generation threads or the server thread.
 */
@ServerScope
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
@CustomLog(topic = "worldgen")
public final class WorldgenVillagerReplacementServerEvents {

    private final WorldgenVillagerReplacementConfig config;

    @SubscribeEvent(priority = EventPriority.LOW)
    public void onFinalizeSpawn(@Nonnull FinalizeSpawnEvent event) {
        if (event.isCanceled() || event.isSpawnCancelled() || !isVanillaStructureVillagerSpawn(event)) {
            return;
        }

        if (!RandomUtil.chance(this.config.replacementChance())) {
            return;
        }

        Villager vanillaVillager = (Villager) event.getEntity();
        BaseVillager replacement = createFinalizedReplacement(event, vanillaVillager);
        if (replacement == null) {
            return;
        }

        if (!event.getLevel().addFreshEntity(replacement)) {
            log.warn("Skipped Settlements replacement for structure villager at {}: the level refused it; left vanilla",
                    vanillaVillager.blockPosition());
            return;
        }

        // Only after the level accepts the replacement, so a refusal leaves the vanilla villager to finalize and spawn
        event.setCanceled(true);
        event.setSpawnCancelled(true);
        log.debug("Replaced structure villager at {} with Settlements villager {}", replacement.blockPosition(), replacement.getUUID());
    }

    /**
     * Builds a Settlements copy of the vanilla villager and finalizes it as a structure spawn.
     *
     * @return the copy, or null when it could not be built, after logging why
     */
    @Nullable
    private static BaseVillager createFinalizedReplacement(@Nonnull FinalizeSpawnEvent event,
                                                           @Nonnull Villager vanillaVillager) {
        ServerLevelAccessor level = event.getLevel();
        try {
            // Copy the pre-finalization state so the replacement can apply its own spawn defaults to the structure data
            BaseVillager replacement = VillagerConversionUtil.createSettlementsCopy(level.getLevel(), vanillaVillager);
            if (replacement == null) {
                log.warn("Skipped Settlements replacement for structure villager at {}: no Settlements villager was created; left vanilla",
                        vanillaVillager.blockPosition());
                return null;
            }

            EventHooks.finalizeMobSpawn(replacement, level, event.getDifficulty(), MobSpawnType.STRUCTURE, event.getSpawnData());
            return replacement;
        } catch (RuntimeException e) {
            // An exception escaping into structure placement aborts generation of the whole chunk
            log.error("Settlements replacement failed for structure villager at {}: left vanilla", vanillaVillager.blockPosition(), e);
            return null;
        }
    }

    private static boolean isVanillaStructureVillagerSpawn(@Nonnull FinalizeSpawnEvent event) {
        // Require the exact class so replacement finalization cannot recursively replace a Settlements villager
        return event.getSpawnType() == MobSpawnType.STRUCTURE
                && event.getEntity().getClass() == Villager.class;
    }

}
