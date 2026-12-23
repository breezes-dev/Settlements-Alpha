package dev.breezes.settlements.presentation.ui.book.day;

import dev.breezes.settlements.application.ui.book.day.VillagerDayIdleActivity;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.execution.ActionRecipient;
import dev.breezes.settlements.infrastructure.minecraft.text.TranslatableNameComponents;
import dev.breezes.settlements.presentation.ui.book.VillagerSyncedFacts;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * The Day pages' lookups that need the client's registries: icons for behaviors and idle activities, and names for
 * recipients.
 */
@ClientSide
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class DayDisplayLookups {

    /**
     * The behavior's icon item, or paper when the client has no such item.
     */
    static ItemStack iconOf(@Nonnull BehaviorDisplayMetadata display) {
        Item item = BuiltInRegistries.ITEM.getOptional(display.iconItemId()).orElse(Items.AIR);
        return new ItemStack(item == Items.AIR ? Items.PAPER : item);
    }

    /**
     * The icon of an idle activity. Work shows the profession's job site when the facts know it, and paper otherwise.
     *
     * @param syncedFacts the villager's synced facts, or null while they have not arrived
     */
    static ItemStack iconOf(@Nonnull VillagerDayIdleActivity activity, @Nullable VillagerSyncedFacts syncedFacts) {
        return new ItemStack(switch (activity) {
            case WORK -> syncedFacts == null || syncedFacts.jobSiteIcon() == null
                    ? Items.PAPER
                    : syncedFacts.jobSiteIcon();
            case MEET -> Items.BELL;
            case IDLE -> Items.POPPY;
            case REST, ASLEEP -> Items.RED_BED;
            case COMBAT -> Items.IRON_SWORD;
            case PANIC, HIDE, PRE_RAID, RAID_HIDE -> Items.SHIELD;
            case RAID_CELEBRATE -> Items.FIREWORK_ROCKET;
            case OTHER -> Items.PAPER;
        });
    }

    /**
     * The recipient's custom name in the client's language, else its entity type's name, or null when it has neither:
     * no name and a type this client does not know.
     */
    @Nullable
    static String recipientNameOf(@Nullable ActionRecipient recipient) {
        if (recipient == null) {
            return null;
        }
        if (recipient.name() != null) {
            String shownName = TranslatableNameComponents.componentOf(recipient.name()).getString();
            if (!shownName.isBlank()) {
                return shownName;
            }
        }
        ResourceLocation typeId = ResourceLocation.tryParse(recipient.entityTypeId());
        if (typeId == null) {
            return null;
        }
        return BuiltInRegistries.ENTITY_TYPE.getOptional(typeId).map(EntityType::getDescription)
                .map(Component::getString).orElse(null);
    }

}
