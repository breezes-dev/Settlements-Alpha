package dev.breezes.settlements.domain.ai.catalog;

import lombok.Builder;
import net.minecraft.resources.ResourceLocation;
import org.apache.commons.lang3.Validate;

/**
 * How a behavior appears to the player.
 *
 * @param displayNameKey the nonblank translation key for the behavior's display name
 * @param iconItemId     the id of the item shown as the behavior's icon
 */
@Builder
public record BehaviorDisplayMetadata(
        String displayNameKey,
        ResourceLocation iconItemId
) {

    public BehaviorDisplayMetadata {
        Validate.notBlank(displayNameKey, "Behavior display name key must not be blank");
        Validate.notNull(iconItemId, "Behavior display icon item id must not be null");
    }

}
