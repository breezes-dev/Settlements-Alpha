package dev.breezes.settlements.infrastructure.minecraft.entities.pet;

import dev.breezes.settlements.domain.tags.SettlementsEntityTypeTags;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtByTargetGoal;

import javax.annotation.Nonnull;

/**
 * Shared target selection and attack exclusions for villager pets.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PetCombatTargeting {

    /**
     * Registers target goals in descending priority for the owner's attacker, the pet's attacker, and the nearest
     * villager enemy.
     */
    public static void registerTargetGoals(@Nonnull TamableAnimal pet) {
        pet.targetSelector.addGoal(1, new OwnerHurtByTargetGoal(pet));
        pet.targetSelector.addGoal(2, new HurtByTargetGoal(pet));
        pet.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(pet, LivingEntity.class, true,
                PetCombatTargeting::isVillagerEnemy));
    }

    /**
     * Returns whether the target is tagged as a villager enemy.
     */
    public static boolean isVillagerEnemy(@Nonnull LivingEntity target) {
        return target.getType().is(SettlementsEntityTypeTags.VILLAGER_ENEMIES);
    }

    /**
     * Returns whether the target is a villager ally or a creeper.
     */
    public static boolean isRefusedTarget(@Nonnull LivingEntity target) {
        EntityType<?> targetType = target.getType();
        return targetType.is(SettlementsEntityTypeTags.VILLAGER_ALLIES) || targetType == EntityType.CREEPER;
    }

}
