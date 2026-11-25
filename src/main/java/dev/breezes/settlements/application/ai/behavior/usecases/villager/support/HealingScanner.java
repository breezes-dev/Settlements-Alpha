package dev.breezes.settlements.application.ai.behavior.usecases.villager.support;

import com.google.common.base.Predicates;
import dev.breezes.settlements.di.ServerScope;
import dev.breezes.settlements.domain.ai.healing.HealingPotionTier;
import dev.breezes.settlements.domain.tags.SettlementsEntityTypeTags;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import jakarta.inject.Inject;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Optional;

/**
 * Decides whom a healer may throw a healing potion at and which potion it throws.
 * <p>
 * This is the only authority on recipient eligibility and potion choice.
 */
@ServerScope
@AllArgsConstructor(access = AccessLevel.PACKAGE, onConstructor_ = @Inject)
public final class HealingScanner {

    private final ThrowPotionsConfig config;

    /**
     * Returns whether the candidate is another living member of the healing recipients tag in the healer's level
     * whose health is below its maximum. A player must also have a reputation with the healer at or above the
     * configured minimum.
     */
    public boolean isEligibleRecipient(@Nonnull BaseVillager healer, @Nonnull LivingEntity candidate) {
        if (candidate == healer
                || !candidate.isAlive()
                || candidate.level() != healer.level()
                || !candidate.getType().is(SettlementsEntityTypeTags.HEALING_RECIPIENTS)
                || candidate.getHealth() >= candidate.getMaxHealth()) {
            return false;
        }

        if (candidate instanceof Player player) {
            int reputation = healer.getGossips().getReputation(player.getUUID(), Predicates.alwaysTrue());
            return reputation >= this.config.minimumPlayerReputation();
        }

        return true;
    }

    /**
     * Returns whether the healer can supply a potion of some tier its expertise allows, ignoring any particular
     * target.
     */
    public boolean canSupplyAnyPotion(@Nonnull BaseVillager healer) {
        int expertiseLevel = healer.getExpertise().getLevel();
        return HealingPotionTier.choose(expertiseLevel, false, tier -> this.canSupply(healer, tier)) != null;
    }

    /**
     * Returns the tier the healer throws at the target, or null when it can supply none that its expertise allows for
     * that target.
     */
    @Nullable
    public HealingPotionTier chooseTier(@Nonnull BaseVillager healer, @Nonnull LivingEntity target) {
        return HealingPotionTier.choose(healer.getExpertise().getLevel(), target.hasEffect(MobEffects.REGENERATION),
                tier -> this.canSupply(healer, tier));
    }

    /**
     * Returns the first splash potion of the tier the healer holds.
     */
    public Optional<ItemStack> findHeldPotion(@Nonnull BaseVillager healer, @Nonnull HealingPotionTier tier) {
        Holder<Potion> potion = potionOf(tier);
        return healer.getSettlementsInventory().findFirst(stack -> isSplashPotionOf(stack, potion));
    }

    /**
     * Returns a new splash potion of the tier.
     */
    public static ItemStack createPotion(@Nonnull HealingPotionTier tier) {
        return PotionContents.createItemStack(Items.SPLASH_POTION, potionOf(tier));
    }

    private boolean canSupply(BaseVillager healer, HealingPotionTier tier) {
        return healer.getSettlementsInventory().requirementsBypassed() || this.findHeldPotion(healer, tier).isPresent();
    }

    private static Holder<Potion> potionOf(HealingPotionTier tier) {
        return switch (tier) {
            case REGENERATION -> Potions.LONG_REGENERATION;
            case STRONG_HEALING -> Potions.STRONG_HEALING;
            case HEALING -> Potions.HEALING;
        };
    }

    private static boolean isSplashPotionOf(ItemStack stack, Holder<Potion> potion) {
        if (!stack.is(Items.SPLASH_POTION)) {
            return false;
        }
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        return contents != null && contents.potion().filter(held -> held.value() == potion.value()).isPresent();
    }

}
