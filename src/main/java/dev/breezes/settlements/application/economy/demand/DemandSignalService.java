package dev.breezes.settlements.application.economy.demand;

import dev.breezes.settlements.bootstrap.registry.attachments.AttachmentRegistry;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.conditions.ICondition;
import dev.breezes.settlements.domain.economy.catalog.ItemMatch;
import dev.breezes.settlements.domain.inventory.VillagerInventory;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.stream.Collectors;

@ServerScope
@NoArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class DemandSignalService {

    private static final ClockTicks STALE_SIGNAL_CUTOFF = ClockTicks.hours(72);

    /**
     * Returns the villager's open requests, first dropping those that are stale or that its stock already meets.
     * May create or update the villager's demand attachment. Must run on the server thread.
     */
    public DemandSignalSet pruneAndGetOpenSignals(@Nonnull BaseVillager villager, long currentGameTime) {
        DemandSignalState currentState = villager.getData(AttachmentRegistry.VILLAGER_DEMAND_SIGNALS);
        DemandSignalSet current = currentState.demandSignalSet();
        // Skipping a filled request without removing it would reopen it when the villager spends the stock
        DemandSignalSet open = current.removeStale(currentGameTime, STALE_SIGNAL_CUTOFF.getTicks())
                .removeSatisfied(match -> villager.getSettlementsInventory().countMatching(match));
        if (!open.equals(current)) {
            villager.setData(AttachmentRegistry.VILLAGER_DEMAND_SIGNALS, currentState.withDemandSignalSet(open));
        }
        return open;
    }

    /**
     * Returns whether the villager holds a demand signal for the key. Neither creates the villager's demand
     * attachment nor prunes stale signals, so it never writes. Allocates nothing.
     */
    public boolean hasSignal(@Nonnull BaseVillager villager, @Nonnull ItemMatch key) {
        DemandSignalState state = villager.getExistingDataOrNull(AttachmentRegistry.VILLAGER_DEMAND_SIGNALS);
        if (state == null) {
            return false;
        }
        // Indexed, since a stream or an iterator would allocate on every probe
        List<DemandSignal> entries = state.demandSignalSet().entries();
        for (int index = 0; index < entries.size(); index++) {
            if (entries.get(index).match().equals(key)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Posts a request for the given match. Replaces any request for that match and preserves its creation time.
     *
     * @param desiredCount the positive total to hold, including items already in stock
     * @throws IllegalArgumentException if desiredCount is not positive, priorityBoost is negative, a supplied
     *                                  pricePerUnitOverride is not positive, or source is blank
     */
    public void emit(@Nonnull BaseVillager villager,
                     @Nonnull ItemMatch key,
                     int desiredCount,
                     int priorityBoost,
                     @Nullable Integer pricePerUnitOverride,
                     @Nonnull String source,
                     long currentGameTime) {
        this.emit(villager, key, List.of(), desiredCount, priorityBoost, pricePerUnitOverride, source, currentGameTime);
    }

    private void emit(@Nonnull BaseVillager villager,
                      @Nonnull ItemMatch key,
                      @Nonnull List<ItemMatch> alternatives,
                      int desiredCount,
                      int priorityBoost,
                      @Nullable Integer pricePerUnitOverride,
                      @Nonnull String source,
                      long currentGameTime) {
        DemandSignalState currentState = villager.getData(AttachmentRegistry.VILLAGER_DEMAND_SIGNALS);
        DemandSignalSet current = currentState.demandSignalSet();
        long createdGameTime = current.find(key)
                .map(DemandSignal::createdGameTime)
                .orElse(currentGameTime);

        DemandSignal entry = DemandSignal.builder()
                .match(key)
                .alternatives(alternatives)
                .desiredCount(desiredCount)
                .priorityBoost(priorityBoost)
                .pricePerUnitOverride(pricePerUnitOverride)
                .source(source)
                .createdGameTime(createdGameTime)
                .lastTouchedGameTime(currentGameTime)
                .build();

        DemandSignalSet updated = current.upsert(entry);
        if (!updated.equals(current)) {
            villager.setData(AttachmentRegistry.VILLAGER_DEMAND_SIGNALS, currentState.withDemandSignalSet(updated));
        }
    }

    /**
     * Returns a precondition that passes when the villager holds enough of the matched item.
     * Emits a demand signal when the villager is short so behaviors can procure it.
     * The gate and signal are suppressed entirely while the villager's item requirements are bypassed.
     */
    public ICondition<BaseVillager> requireItem(@Nonnull ItemMatch match,
                                                int quantity,
                                                int priorityBoost,
                                                @Nonnull String source) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("requireItem quantity must be positive");
        }
        String name = "RequireItem:" + match.asDebugString();
        return ICondition.named(name, villager -> {
            if (villager == null) {
                return false;
            }
            VillagerInventory inventory = villager.getSettlementsInventory();
            if (inventory.requirementsBypassed()) {
                return true;
            }
            if (inventory.countMatching(match) >= quantity) {
                // Clear any signal previously emitted for this match so chest/trade stop procuring
                this.remove(villager, match);
                return true;
            }
            this.emit(villager, match, quantity, priorityBoost, null, source, villager.level().getGameTime());
            return false;
        });
    }

    /**
     * Creates a precondition that passes when any one match reaches the required total. A null villager fails.
     * A villager that bypasses inventory requirements passes without changing its requests.
     * <p>
     * If the stock falls short, the condition requests each match so the villager can obtain whichever is easiest.
     * If any one match meets the total, the condition clears the requests for every match in the list.
     *
     * @param matches  the nonempty list of acceptable matches
     * @param quantity the positive total to hold for a single match
     * @throws IllegalArgumentException if matches is empty or quantity is not positive
     */
    public ICondition<BaseVillager> requireAny(@Nonnull List<ItemMatch> matches,
                                               int quantity,
                                               int priorityBoost,
                                               @Nonnull String source) {
        if (matches.isEmpty()) {
            throw new IllegalArgumentException("requireAny matches must not be empty");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("requireAny quantity must be positive");
        }
        String name = "RequireAny:" + matches.stream()
                .map(ItemMatch::asDebugString)
                .collect(Collectors.joining("|"));
        return ICondition.named(name, villager -> {
            if (villager == null) {
                return false;
            }
            VillagerInventory inventory = villager.getSettlementsInventory();
            if (inventory.requirementsBypassed()) {
                return true;
            }
            for (ItemMatch match : matches) {
                if (inventory.countMatching(match) >= quantity) {
                    // Any-of satisfied — clear signals for all alternatives, not just the satisfied one
                    for (ItemMatch m : matches) {
                        this.remove(villager, m);
                    }
                    return true;
                }
            }
            // Nothing satisfies — emit one signal per match so chest/trade can pick whichever the world makes easiest
            long now = villager.level().getGameTime();
            for (ItemMatch match : matches) {
                List<ItemMatch> alternatives = matches.stream()
                        .filter(other -> !other.equals(match))
                        .toList();
                this.emit(villager, match, alternatives, quantity, priorityBoost, null, source, now);
            }
            return false;
        });
    }

    public void remove(@Nonnull BaseVillager villager, @Nonnull ItemMatch key) {
        DemandSignalState currentState = villager.getData(AttachmentRegistry.VILLAGER_DEMAND_SIGNALS);
        DemandSignalSet current = currentState.demandSignalSet();
        DemandSignalSet updated = current.remove(key);
        if (!updated.equals(current)) {
            villager.setData(AttachmentRegistry.VILLAGER_DEMAND_SIGNALS, currentState.withDemandSignalSet(updated));
        }
    }

}
