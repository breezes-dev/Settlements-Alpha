package dev.breezes.settlements.application.ai.behavior.usecases.villager.donation;

import dev.breezes.settlements.application.ai.execution.InteractionCategory;
import dev.breezes.settlements.application.ai.execution.InteractionTargetClaims;
import dev.breezes.settlements.application.economy.VillagerWallet;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.memory.MemoryTypeRegistry;
import dev.breezes.settlements.domain.ai.perception.PerceivedEntities;
import dev.breezes.settlements.domain.ai.perception.SensedEntity;
import dev.breezes.settlements.domain.genetics.GeneType;
import dev.breezes.settlements.domain.world.CivilDateTime;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

/**
 * Decides which villagers a donor may give emeralds to.
 * <p>
 * This is the only authority on recipient eligibility.
 */
@ServerScope
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class DonationScanner {

    private final VillagerWallet villagerWallet;
    private final DonationConfig config;
    private final InteractionTargetClaims targetClaims;

    /**
     * Returns the emeralds the donor keeps for itself, which depend on its charisma.
     */
    public int comfortOf(@Nonnull BaseVillager donor) {
        double charisma = donor.getGenetics().getGeneValue(GeneType.CHARISMA);
        return DonationAmountCalculator.comfort(charisma, this.config.baseComfort(), this.config.comfortImpact(), this.config.floor());
    }

    /**
     * Returns whether the donor may give to the candidate now: the donor holds more than its comfort cushion, and the
     * candidate is another living villager in the donor's level whose balance is below the floor and who can receive a
     * safe donation of at least the minimum.
     */
    public boolean isEligibleRecipient(@Nonnull BaseVillager donor, @Nonnull BaseVillager candidate) {
        int comfort = this.comfortOf(donor);
        int donorBalance = this.villagerWallet.getBalance(donor);
        return donorBalance > comfort && this.isEligible(candidate, donor, donorBalance, comfort);
    }

    /**
     * Returns the sensed eligible recipient with the lowest balance, ignoring recipients a live claim holds in
     * {@link InteractionCategory#DONATION}, or null when the donor cannot afford to give or no recipient qualifies.
     * Allocates nothing.
     *
     * @param gameTime current simulation time, in ticks
     * @param now      current civil time
     */
    @Nullable
    public BaseVillager findNeediestUnclaimedRecipient(@Nonnull BaseVillager donor, long gameTime, @Nonnull CivilDateTime now) {
        int comfort = this.comfortOf(donor);
        int donorBalance = this.villagerWallet.getBalance(donor);
        if (donorBalance <= comfort) {
            return null;
        }

        List<SensedEntity> sensedEntities = donor.getSettlementsBrain()
                .getMemory(MemoryTypeRegistry.NEARBY_SENSED_ENTITIES)
                .orElse(PerceivedEntities.empty())
                .entities();
        BaseVillager neediest = null;
        int lowestBalance = Integer.MAX_VALUE;
        for (int index = 0; index < sensedEntities.size(); index++) {
            if (!(sensedEntities.get(index).entity() instanceof BaseVillager candidate)
                    || !this.isEligible(candidate, donor, donorBalance, comfort)
                    || this.targetClaims.isHeld(candidate.getUUID(), InteractionCategory.DONATION, gameTime, now)) {
                continue;
            }

            int candidateBalance = this.villagerWallet.getBalance(candidate);
            if (candidateBalance < lowestBalance) {
                neediest = candidate;
                lowestBalance = candidateBalance;
            }
        }

        return neediest;
    }

    private boolean isEligible(BaseVillager candidate, BaseVillager donor, int donorBalance, int comfort) {
        if (candidate == donor || !candidate.isAlive() || candidate.level() != donor.level()) {
            return false;
        }

        int recipientBalance = this.villagerWallet.getBalance(candidate);
        if (recipientBalance >= this.config.floor()) {
            return false;
        }

        return DonationAmountCalculator.cap(this.config.floor(), recipientBalance, donorBalance, comfort) >= this.config.minDonation();
    }

}
