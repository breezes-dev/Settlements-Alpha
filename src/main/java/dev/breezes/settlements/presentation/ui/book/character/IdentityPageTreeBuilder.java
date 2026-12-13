package dev.breezes.settlements.presentation.ui.book.character;

import dev.breezes.settlements.application.ui.book.VillagerHungerCategory;
import dev.breezes.settlements.application.ui.book.VillagerLiveFactsSnapshot;
import dev.breezes.settlements.domain.personality.OriginType;
import dev.breezes.settlements.presentation.ui.book.NodeTreePage;
import dev.breezes.settlements.presentation.ui.book.VillagerBookFacts;
import dev.breezes.settlements.presentation.ui.book.VillagerSyncedFacts;
import dev.breezes.settlements.presentation.ui.pages.PageBannerNode;
import dev.breezes.settlements.presentation.ui.pages.PageColumn;
import dev.breezes.settlements.presentation.ui.pages.PageIconRowNode;
import dev.breezes.settlements.presentation.ui.pages.PageInks;
import dev.breezes.settlements.presentation.ui.pages.PageKeyedLineNode;
import dev.breezes.settlements.presentation.ui.pages.PageNode;
import dev.breezes.settlements.presentation.ui.pages.PageStackNode;
import dev.breezes.settlements.presentation.ui.pages.PageTextLineNode;
import dev.breezes.settlements.presentation.ui.pages.PageTitleNode;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Objects;
import java.util.Set;

/**
 * Builder for the identity page of the Persona chapter.
 * Its content fills the page's content column.
 */
@ClientSide
public final class IdentityPageTreeBuilder implements NodeTreePage.TreeBuilder {

    private static final String KEY_PREFIX = "ui.settlements.book.";

    private static final int REPUTATION_HOSTILE_AT_MOST = -100;
    private static final int REPUTATION_DISLIKED_AT_MOST = -25;
    private static final int REPUTATION_TRUSTED_AT_LEAST = 20;
    private static final int REPUTATION_GRATEFUL_AT_LEAST = 100;

    private static final Set<VillagerBookFacts.Group> GROUPS_READ =
            Set.of(VillagerBookFacts.Group.SYNCED_FACTS, VillagerBookFacts.Group.LIVE_FACTS);

    private final Component villagerName;

    /**
     * @param villagerName the name to display across every change in the facts
     */
    public IdentityPageTreeBuilder(@Nonnull Component villagerName) {
        Validate.notNull(villagerName, "The identity page needs the villager's name");
        this.villagerName = villagerName;
    }

    @Override
    public Set<VillagerBookFacts.Group> groupsRead() {
        return GROUPS_READ;
    }

    /**
     * Builds the villager's identity page. Without any facts, shows only the name, banners, field labels, and bed and
     * bell icons.
     */
    @Override
    public PageNode buildTree(@Nonnull VillagerBookFacts facts) {
        // Reserve space for missing values so the layout stays stable when the facts arrive
        Component professionLine = Component.empty();
        int professionInk = PageInks.PRIMARY;
        Component healthText = Component.empty();
        VillagerSyncedFacts syncedFacts = facts.syncedFacts();
        if (syncedFacts != null) {
            professionLine = professionLineOf(syncedFacts);
            if (syncedFacts.baby() || syncedFacts.profession() == VillagerProfession.NONE) {
                professionInk = PageInks.SECONDARY;
            }
            healthText = text("health", (int) Math.ceil(syncedFacts.currentHealth()),
                    (int) Math.ceil(syncedFacts.maxHealth()));
        }

        Component originLine = Component.empty();
        Component reputationWord = Component.empty();
        Component reputationScoreText = null;
        Component hungerWord = Component.empty();
        Component hungerPercentText = null;
        PageNode bedRow = placeRowAwaitingPosition(new ItemStack(Items.RED_BED), text("place.bed"));
        PageNode bellRow = placeRowAwaitingPosition(new ItemStack(Items.BELL), text("place.bell"));
        VillagerLiveFactsSnapshot liveFacts = facts.liveFacts();
        if (liveFacts != null) {
            originLine = text(originKeySuffix(liveFacts.origin()));
            reputationWord = reputationWord(liveFacts.reputation());
            reputationScoreText = text("reputation.score", liveFacts.reputation());
            hungerWord = text(hungerKeySuffix(liveFacts.hungerCategory()));
            hungerPercentText = text("hunger.percent_full", liveFacts.hungerPercent());
            bedRow = placeRow(new ItemStack(Items.RED_BED), text("place.bed"), liveFacts.bedPos());
            bellRow = placeRow(new ItemStack(Items.BELL), text("place.bell"), liveFacts.bellPos());
        }
        PageNode jobSiteRow = jobSiteRow(syncedFacts, liveFacts);

        return PageStackNode.startingWith(new PageTitleNode(this.villagerName))
                .thenAfterGap(2, this.oneLine(professionLine, professionInk))
                .thenAfterGap(1, this.oneLine(originLine, PageInks.SECONDARY))
                .thenAfterGap(6, new PageBannerNode(text("banner.standing")))
                .thenAfterGap(2, new PageKeyedLineNode(text("key.reputation"), reputationWord, reputationScoreText))
                .thenAfterGap(6, new PageBannerNode(text("banner.wellbeing")))
                .thenAfterGap(2, new PageKeyedLineNode(text("key.health"), healthText))
                .thenAfterGap(2, new PageKeyedLineNode(text("key.hunger"), hungerWord, hungerPercentText))
                .thenAfterGap(6, new PageBannerNode(text("banner.home_and_work")))
                .thenAfterGap(2, bedRow)
                .thenAfterGap(1, jobSiteRow)
                .thenAfterGap(1, bellRow)
                .build();
    }

    private PageNode oneLine(@Nonnull Component text, int ink) {
        return PageTextLineNode.builder()
                .text(text)
                .ink(ink)
                .left(PageColumn.TEXT_LEFT)
                .roomWidth(PageColumn.TEXT_WIDTH)
                .build();
    }

    private static Component professionLineOf(@Nonnull VillagerSyncedFacts syncedFacts) {
        if (syncedFacts.baby()) {
            return text("profession.too_young");
        }
        if (syncedFacts.profession() == VillagerProfession.NONE) {
            return text("profession.unemployed");
        }

        // Match vanilla's profession translation keys to reuse names from Minecraft and mod language files
        ResourceLocation professionKey = BuiltInRegistries.VILLAGER_PROFESSION.getKey(syncedFacts.profession());
        String namespacePart = "";
        if (!"minecraft".equals(professionKey.getNamespace())) {
            namespacePart = professionKey.getNamespace() + ".";
        }
        Component professionName = Component.translatable(
                EntityType.VILLAGER.getDescriptionId() + '.' + namespacePart + professionKey.getPath());
        if (syncedFacts.profession() == VillagerProfession.NITWIT) {
            return professionName;
        }
        return text("profession", Component.translatable("merchant.level." + syncedFacts.professionLevel()),
                professionName);
    }

    private static String originKeySuffix(@Nonnull OriginType origin) {
        return switch (origin) {
            case BRED -> "origin.bred";
            case WORLDGEN -> "origin.worldgen";
            case ZOMBIE_CONVERTED -> "origin.zombie_converted";
            case UNKNOWN -> "origin.unknown";
        };
    }

    private static String hungerKeySuffix(@Nonnull VillagerHungerCategory hungerCategory) {
        return switch (hungerCategory) {
            case WELL_FED -> "hunger.well_fed";
            case HUNGRY -> "hunger.hungry";
            case STARVING -> "hunger.starving";
        };
    }

    private static Component reputationWord(int reputation) {
        String word;
        if (reputation <= REPUTATION_HOSTILE_AT_MOST) {
            word = "hostile";
        } else if (reputation <= REPUTATION_DISLIKED_AT_MOST) {
            word = "disliked";
        } else if (reputation < 0) {
            word = "wary";
        } else if (reputation == 0) {
            word = "neutral";
        } else if (reputation < REPUTATION_TRUSTED_AT_LEAST) {
            word = "liked";
        } else if (reputation < REPUTATION_GRATEFUL_AT_LEAST) {
            word = "trusted";
        } else {
            word = "grateful";
        }
        return text("reputation." + word);
    }

    /**
     * Builds the job-site row. Known babies have a dandelion icon and localized absence text regardless of the job-site
     * position. Adults use a paper icon when the profession's workstation item is unknown and omit position text when
     * live facts are missing.
     */
    private static PageNode jobSiteRow(@Nullable VillagerSyncedFacts syncedFacts,
                                       @Nullable VillagerLiveFactsSnapshot liveFacts) {
        if (syncedFacts == null) {
            return PageIconRowNode.builder()
                    .name(text("place.job_site"))
                    .build();
        }
        if (syncedFacts.baby()) {
            // Ignore a reported job site because babies are too young to work
            return placeRow(new ItemStack(Items.DANDELION), text("place.job_site"), null);
        }
        ItemStack icon = new ItemStack(Objects.requireNonNullElse(syncedFacts.jobSiteIcon(), Items.PAPER));
        if (liveFacts == null) {
            return placeRowAwaitingPosition(icon, text("place.job_site"));
        }
        return placeRow(icon, text("place.job_site"), liveFacts.jobSitePos());
    }

    /**
     * Builds a place row showing the position in primary ink, or the localized absence text in secondary ink when the
     * place has none.
     *
     * @param position the place's position, or null if it has none
     */
    private static PageNode placeRow(@Nonnull ItemStack icon,
                                     @Nonnull Component placeName,
                                     @Nullable BlockPos position) {
        if (position == null) {
            return PageIconRowNode.builder()
                    .icon(icon)
                    .name(placeName)
                    .value(text("place.none"))
                    .valueInk(PageInks.SECONDARY)
                    .build();
        }
        return PageIconRowNode.builder()
                .icon(icon)
                .name(placeName)
                .value(Component.literal(position.getX() + ", " + position.getY() + ", " + position.getZ()))
                .valueInk(PageInks.PRIMARY)
                .build();
    }

    private static PageNode placeRowAwaitingPosition(@Nonnull ItemStack icon, @Nonnull Component placeName) {
        return PageIconRowNode.builder()
                .icon(icon)
                .name(placeName)
                .build();
    }

    private static Component text(@Nonnull String keySuffix, @Nonnull Object... arguments) {
        return Component.translatable(KEY_PREFIX + keySuffix, arguments);
    }

}
