package dev.breezes.settlements.infrastructure.minecraft.attachments;

import dev.breezes.settlements.bootstrap.registry.attachments.AttachmentRegistry;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.world.entity.LivingEntity;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VillagerHungerAttachment {

    public static final float INITIAL_HUNGER = 1.0f;

    /**
     * Reads the villager's hunger, defaulting to full for an absent attachment.
     */
    public static float getHunger(LivingEntity entity) {
        return entity.getExistingData(AttachmentRegistry.VILLAGER_HUNGER).orElse(INITIAL_HUNGER);
    }

    public static void setHunger(LivingEntity entity, float hunger) {
        entity.setData(AttachmentRegistry.VILLAGER_HUNGER, hunger);
    }

}
