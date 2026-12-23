package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.application.ui.book.day.VillagerDayPlanSnapshot;
import dev.breezes.settlements.presentation.ui.book.character.AroundTheVillagePageTreeBuilder;
import dev.breezes.settlements.presentation.ui.book.character.IdentityPageTreeBuilder;
import dev.breezes.settlements.presentation.ui.book.character.NaturePageTreeBuilder;
import dev.breezes.settlements.presentation.ui.book.day.BabyDayNotePageTreeBuilder;
import dev.breezes.settlements.presentation.ui.book.day.BabyDayPicturePage;
import dev.breezes.settlements.presentation.ui.book.day.TodayAgendaPageTreeBuilder;
import dev.breezes.settlements.presentation.ui.book.day.TodayNowPageTreeBuilder;
import dev.breezes.settlements.presentation.ui.book.day.TomorrowAgendaPageTreeBuilder;
import dev.breezes.settlements.presentation.ui.book.day.TomorrowDayTypePageTreeBuilder;
import dev.breezes.settlements.presentation.ui.book.goods.BelongingsPageTreeBuilder;
import dev.breezes.settlements.presentation.ui.book.goods.SellsAndNeedsPageTreeBuilder;
import dev.breezes.settlements.presentation.ui.book.pets.PetPortrait;
import dev.breezes.settlements.presentation.ui.book.pets.PetPortraits;
import dev.breezes.settlements.presentation.ui.book.pets.PetsPageTreeBuilder;
import dev.breezes.settlements.presentation.ui.book.pets.RoomForMorePageTreeBuilder;
import dev.breezes.settlements.presentation.ui.pages.PageColumn;
import dev.breezes.settlements.presentation.ui.pages.PageNode;
import dev.breezes.settlements.presentation.ui.pages.PageRuledHeadingNode;
import dev.breezes.settlements.presentation.ui.pages.PageSide;
import dev.breezes.settlements.presentation.ui.pages.PageStackNode;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The book's spreads in chapter and reading order, with applied availability held steady as the displayed facts
 * change. Every chapter has at least one spread, and its first spread is always available.
 */
@ClientSide
public final class BookPageSequence {

    private final Map<BookChapter, List<BookSpread>> spreadsByChapter;

    private final List<NodeTreePage> pagesShowingValues;

    /**
     * The latest reasons for unavailable spreads, indexed by chapter ordinal and then spread index. A null entry
     * means the spread is available.
     */
    private final Component[][] latestUnavailableReasons;

    /**
     * The applied reasons, in the same layout as {@link #latestUnavailableReasons}.
     */
    private final Component[][] appliedUnavailableReasons;

    /**
     * Copies the chapter spread lists and the list of pages with changing content. Initializes the latest and applied
     * availability from {@link VillagerBookFacts#NONE}.
     *
     * @param spreadsByChapter   a nonempty list of spreads in reading order for each chapter
     * @param pagesShowingValues the pages from the supplied spreads with content that changes with the villager's facts
     * @throws IllegalArgumentException if a chapter has no spreads or its first spread's rule is anything other than
     *                                  {@link BookSpreadAvailability#ALWAYS}
     * @throws NullPointerException     if either argument or any list element is null
     */
    BookPageSequence(@Nonnull Map<BookChapter, List<BookSpread>> spreadsByChapter,
                     @Nonnull List<NodeTreePage> pagesShowingValues) {
        BookChapter[] chapters = BookChapter.values();
        Map<BookChapter, List<BookSpread>> copy = new EnumMap<>(BookChapter.class);
        this.latestUnavailableReasons = new Component[chapters.length][];
        this.appliedUnavailableReasons = new Component[chapters.length][];
        for (BookChapter chapter : chapters) {
            List<BookSpread> spreads = spreadsByChapter.get(chapter);
            Validate.isTrue(spreads != null && !spreads.isEmpty(), "Chapter %s has no spreads", chapter);
            Validate.isTrue(spreads.get(0).availability() == BookSpreadAvailability.ALWAYS,
                    "The first spread of chapter %s must always be available", chapter);
            copy.put(chapter, List.copyOf(spreads));
            this.latestUnavailableReasons[chapter.ordinal()] = new Component[spreads.size()];
            this.appliedUnavailableReasons[chapter.ordinal()] = new Component[spreads.size()];
        }
        this.spreadsByChapter = copy;
        this.pagesShowingValues = List.copyOf(pagesShowingValues);
        this.evaluateLatestAvailability(VillagerBookFacts.NONE);
        this.applyLatestAvailability();
    }

    /**
     * Creates the villager's page sequence and assigns backgrounds in reading order, left page before right page on
     * each spread. Day has one spread for a baby and two for an adult, Today and Tomorrow in that order.
     * Tomorrow can be opened only while the facts hold a plan for the next day. Goods has one spread, Belongings on
     * the left and Sells and Needs on the right. Pets has one spread, Pets on the left and Room for more on the right,
     * which a baby's book fills with a picture and a note instead.
     * <p>
     * The chosen spreads stay fixed for the life of the sequence, even when the villager grows up.
     *
     * @param font           the font for the page content
     * @param backgroundDeal the source of successive background textures
     * @param villagerName   the display name for the identity page
     * @param baby           whether the villager is a baby when the book opens
     * @param petPortraits   the portraits the Pets page draws from
     * @param findPet        points the reader to the pet with the entity UUID, and answers whether it could
     */
    public static BookPageSequence createForVillager(@Nonnull Font font,
                                                     @Nonnull PageBackgroundDeal backgroundDeal,
                                                     @Nonnull Component villagerName,
                                                     boolean baby,
                                                     @Nonnull PetPortraits<PetPortrait> petPortraits,
                                                     @Nonnull Predicate<UUID> findPet) {
        // Build in reading order because background assignment advances with each page
        NodeTreePage identity = new NodeTreePage(new IdentityPageTreeBuilder(villagerName),
                backgroundDeal.dealNextBackgroundTexture(), PageSide.LEFT, font);
        NodeTreePage aroundTheVillage = new NodeTreePage(new AroundTheVillagePageTreeBuilder(),
                backgroundDeal.dealNextBackgroundTexture(), PageSide.RIGHT, font);
        BookSpread persona = BookSpread.builder()
                .name(BookChapter.PERSONA.getName())
                .leftPage(identity)
                .rightPage(aroundTheVillage)
                .build();
        NodeTreePage nature = new NodeTreePage(new NaturePageTreeBuilder(), backgroundDeal.dealNextBackgroundTexture(),
                PageSide.LEFT, font);
        BookSpread talents = BookSpread.builder()
                .name(BookChapter.TALENTS.getName())
                .leftPage(nature)
                .rightPage(headedPlaceholderPage("ui.settlements.book.skills.heading", PageSide.RIGHT,
                        PageColumn.BOTTOM, backgroundDeal, font))
                .build();
        List<BookSpread> daySpreads;
        List<NodeTreePage> pagesShowingValues = new ArrayList<>(List.of(identity, aroundTheVillage, nature));
        if (baby) {
            BabyDayPicturePage picture = new BabyDayPicturePage(backgroundDeal.dealNextBackgroundTexture(),
                    PageSide.LEFT);
            NodeTreePage note = new NodeTreePage(new BabyDayNotePageTreeBuilder(),
                    backgroundDeal.dealNextBackgroundTexture(), PageSide.RIGHT, font);
            daySpreads = List.of(BookSpread.builder()
                    .name(BookChapter.DAY.getName())
                    .leftPage(picture)
                    .rightPage(note)
                    .build());
        } else {
            NodeTreePage todayNow = new NodeTreePage(new TodayNowPageTreeBuilder(),
                    backgroundDeal.dealNextBackgroundTexture(), PageSide.LEFT, font);
            NodeTreePage todayAgenda = new NodeTreePage(new TodayAgendaPageTreeBuilder(),
                    backgroundDeal.dealNextBackgroundTexture(), PageSide.RIGHT, font);
            BookSpread today = BookSpread.builder()
                    .name(Component.translatable("ui.settlements.book.spread.today"))
                    .leftPage(todayNow)
                    .rightPage(todayAgenda)
                    .availability(BookSpreadAvailability.ALWAYS)
                    .build();
            NodeTreePage tomorrowDayType = new NodeTreePage(new TomorrowDayTypePageTreeBuilder(),
                    backgroundDeal.dealNextBackgroundTexture(), PageSide.LEFT, font);
            NodeTreePage tomorrowAgenda = new NodeTreePage(new TomorrowAgendaPageTreeBuilder(),
                    backgroundDeal.dealNextBackgroundTexture(), PageSide.RIGHT, font);
            BookSpread tomorrow = BookSpread.builder()
                    .name(Component.translatable("ui.settlements.book.spread.tomorrow"))
                    .leftPage(tomorrowDayType)
                    .rightPage(tomorrowAgenda)
                    .availability(createTomorrowAvailabilityRule())
                    .build();
            pagesShowingValues.addAll(List.of(todayNow, todayAgenda, tomorrowDayType, tomorrowAgenda));
            daySpreads = List.of(today, tomorrow);
        }
        NodeTreePage belongings = new NodeTreePage(new BelongingsPageTreeBuilder(),
                backgroundDeal.dealNextBackgroundTexture(), PageSide.LEFT, font);
        NodeTreePage sellsAndNeeds = new NodeTreePage(new SellsAndNeedsPageTreeBuilder(),
                backgroundDeal.dealNextBackgroundTexture(), PageSide.RIGHT, font);
        pagesShowingValues.addAll(List.of(belongings, sellsAndNeeds));
        BookSpread goods = BookSpread.builder()
                .name(BookChapter.GOODS.getName())
                .leftPage(belongings)
                .rightPage(sellsAndNeeds)
                .build();
        NodeTreePage petList = new NodeTreePage(new PetsPageTreeBuilder(baby, petPortraits, findPet),
                backgroundDeal.dealNextBackgroundTexture(), PageSide.LEFT, font);
        NodeTreePage roomForMore = new NodeTreePage(new RoomForMorePageTreeBuilder(villagerName, baby),
                backgroundDeal.dealNextBackgroundTexture(), PageSide.RIGHT, font);
        pagesShowingValues.addAll(List.of(petList, roomForMore));
        BookSpread pets = BookSpread.builder()
                .name(BookChapter.PETS.getName())
                .leftPage(petList)
                .rightPage(roomForMore)
                .build();

        return new BookPageSequence(Map.of(
                BookChapter.PERSONA, List.of(persona),
                BookChapter.TALENTS, List.of(talents),
                BookChapter.DAY, daySpreads,
                BookChapter.GOODS, List.of(goods),
                BookChapter.PETS, List.of(pets)),
                pagesShowingValues);
    }

    /**
     * The chapter's spreads in reading order.
     */
    public List<BookSpread> getSpreads(@Nonnull BookChapter chapter) {
        return this.spreadsByChapter.get(chapter);
    }

    /**
     * Shows the facts on pages that display them and updates the latest spread availability. Leaves applied
     * availability unchanged.
     *
     * @param facts the villager's facts to display, any of whose groups may be missing
     */
    void showFacts(@Nonnull VillagerBookFacts facts) {
        for (NodeTreePage page : this.pagesShowingValues) {
            page.showFacts(facts);
        }
        this.evaluateLatestAvailability(facts);
    }

    /**
     * Marks the pages that depend on the client's item tags for a rebuild.
     */
    void markItemTagsReloaded() {
        for (NodeTreePage page : this.pagesShowingValues) {
            page.markItemTagsReloaded();
        }
    }

    /**
     * Applies the latest spread availability without allocating.
     *
     * @return whether any spread's applied reason changed
     */
    boolean applyLatestAvailability() {
        boolean changed = false;
        for (int chapterIndex = 0; chapterIndex < this.latestUnavailableReasons.length; chapterIndex++) {
            Component[] latest = this.latestUnavailableReasons[chapterIndex];
            Component[] applied = this.appliedUnavailableReasons[chapterIndex];
            for (int spreadIndex = 0; spreadIndex < latest.length; spreadIndex++) {
                if (!Objects.equals(latest[spreadIndex], applied[spreadIndex])) {
                    applied[spreadIndex] = latest[spreadIndex];
                    changed = true;
                }
            }
        }
        return changed;
    }

    /**
     * The applied reason the spread cannot be opened, or null if it can.
     *
     * @throws IndexOutOfBoundsException if the chapter has no spread at the index
     */
    @Nullable
    Component getAppliedUnavailableReason(@Nonnull BookChapter chapter, int spreadIndex) {
        return this.appliedUnavailableReasons[chapter.ordinal()][spreadIndex];
    }

    private void evaluateLatestAvailability(@Nonnull VillagerBookFacts facts) {
        for (BookChapter chapter : BookChapter.values()) {
            List<BookSpread> spreads = this.spreadsByChapter.get(chapter);
            Component[] latest = this.latestUnavailableReasons[chapter.ordinal()];
            for (int spreadIndex = 0; spreadIndex < latest.length; spreadIndex++) {
                latest[spreadIndex] = spreads.get(spreadIndex).availability().unavailableReason(facts);
            }
        }
    }

    /**
     * Creates the rule that allows opening only while the facts hold a plan for tomorrow. A snapshot reporting no plan
     * counts as none.
     */
    static BookSpreadAvailability createTomorrowAvailabilityRule() {
        Component reason = Component.translatable("ui.settlements.book.spread.tomorrow.unavailable");
        return facts -> {
            VillagerDayPlanSnapshot tomorrowPlan = facts.tomorrowPlan();
            if (tomorrowPlan == null || tomorrowPlan.plan() == null) {
                return reason;
            }
            return null;
        };
    }

    /**
     * Builds a placeholder with a translated heading and scribbles.
     *
     * @param columnFoot the exclusive bottom y-coordinate for scribbles, in page pixels
     */
    private static BookPage headedPlaceholderPage(@Nonnull String headingKey,
                                                  @Nonnull PageSide side,
                                                  int columnFoot,
                                                  @Nonnull PageBackgroundDeal backgroundDeal,
                                                  @Nonnull Font font) {
        PageNode heading = new PageRuledHeadingNode(Component.translatable(headingKey));
        // Leave a gap so the scribbles stay clear of the heading rule
        PageNode headedScribbles = PageStackNode.startingWith(heading)
                .thenAfterGap(2, new PlaceholderScribblesNode(columnFoot))
                .build();
        return new NodeTreePage(headedScribbles, backgroundDeal.dealNextBackgroundTexture(), side, font);
    }

}
