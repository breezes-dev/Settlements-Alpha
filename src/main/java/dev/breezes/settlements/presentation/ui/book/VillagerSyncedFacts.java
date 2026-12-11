package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.Builder;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Optional;

/**
 * A snapshot of a villager's vanilla-synced book facts and the job-site icon derived on the client.
 *
 * @param jobSiteIcon the profession's workstation item, or null if no item was found
 */
@ClientSide
@Builder
public record VillagerSyncedFacts(
        float currentHealth,
        float maxHealth,
        boolean baby,
        VillagerProfession profession,
        int professionLevel,
        @Nullable Item jobSiteIcon
) {

    /**
     * Reads the villager's synced facts and derives its job-site icon. The profession level is at least 1.
     */
    public static VillagerSyncedFacts readFrom(@Nonnull Villager villager) {
        VillagerData villagerData = villager.getVillagerData();
        return VillagerSyncedFacts.builder()
                .currentHealth(villager.getHealth())
                .maxHealth(villager.getMaxHealth())
                .baby(villager.isBaby())
                .profession(villagerData.getProfession())
                .professionLevel(villagerData.getLevel())
                .jobSiteIcon(deriveJobSiteIcon(villagerData.getProfession()))
                .build();
    }

    /**
     * Whether the villager still shows these facts. It allocates nothing.
     */
    public boolean matches(@Nonnull Villager villager) {
        VillagerData villagerData = villager.getVillagerData();
        return villager.getHealth() == this.currentHealth && villager.getMaxHealth() == this.maxHealth
                && villager.isBaby() == this.baby && villagerData.getProfession() == this.profession
                && villagerData.getLevel() == this.professionLevel;
    }

    /**
     * The first block item in the first point of interest that matches the profession's job-site predicate. Null if
     * no point of interest matches or none of its blocks has an item.
     */
    @Nullable
    private static Item deriveJobSiteIcon(@Nonnull VillagerProfession profession) {
        // Using the profession's job-site predicate supports modded workstations
        Optional<Holder.Reference<PoiType>> jobSitePoiType = BuiltInRegistries.POINT_OF_INTEREST_TYPE.holders()
                .filter(profession.heldJobSite())
                .findFirst();
        if (jobSitePoiType.isEmpty()) {
            return null;
        }

        // A job site can match several blocks, including modded blocks with no item
        return jobSitePoiType.get().value().matchingStates().stream()
                .map(state -> state.getBlock().asItem())
                .filter(item -> item != Items.AIR)
                .findFirst()
                .orElse(null);
    }

}
