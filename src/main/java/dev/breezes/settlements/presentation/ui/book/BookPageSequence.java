package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.presentation.ui.book.character.AroundTheVillagePageTreeBuilder;
import dev.breezes.settlements.presentation.ui.book.character.IdentityPageTreeBuilder;
import dev.breezes.settlements.presentation.ui.book.character.NaturePageTreeBuilder;
import dev.breezes.settlements.presentation.ui.book.day.BabyDayNotePageTreeBuilder;
import dev.breezes.settlements.presentation.ui.book.day.BabyDayPicturePage;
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
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The book's spreads, chapter by chapter in reading order. Every chapter holds at least one spread.
 */
@ClientSide
public final class BookPageSequence {

    private static final String PLACEHOLDER_KEY_PREFIX = "ui.settlements.book.placeholder.";

    private static final int ADULT_DAY_SPREAD_COUNT = 2;

    private final Map<BookChapter, List<BookSpread>> spreadsByChapter;

    private final List<NodeTreePage> pagesShowingValues;

    /**
     * Copies the chapter spread lists and the list of pages with changing content.
     *
     * @param spreadsByChapter   a nonempty list of spreads in reading order for each chapter
     * @param pagesShowingValues the pages from the supplied spreads with content that changes with the villager's facts
     * @throws IllegalArgumentException if a chapter is missing or has no spreads
     * @throws NullPointerException     if either argument or an element of either kind of list is null
     */
    private BookPageSequence(@Nonnull Map<BookChapter, List<BookSpread>> spreadsByChapter,
                             @Nonnull List<NodeTreePage> pagesShowingValues) {
        Map<BookChapter, List<BookSpread>> copy = new EnumMap<>(BookChapter.class);
        for (BookChapter chapter : BookChapter.values()) {
            List<BookSpread> spreads = spreadsByChapter.get(chapter);
            Validate.isTrue(spreads != null && !spreads.isEmpty(), "Chapter %s has no spreads", chapter);
            copy.put(chapter, List.copyOf(spreads));
        }
        this.spreadsByChapter = copy;
        this.pagesShowingValues = List.copyOf(pagesShowingValues);
    }

    /**
     * Creates the villager's page sequence and assigns backgrounds in reading order, left page before right page on
     * each spread. Day has one spread for a baby and two for an adult, Today and Tomorrow in that order.
     * <p>
     * The chosen spreads stay fixed for the life of the sequence, even when the villager grows up.
     *
     * @param font           the font for the page content
     * @param backgroundDeal the source of successive background textures
     * @param villagerName   the display name for the identity page
     * @param baby           whether the villager is a baby when the book opens
     */
    public static BookPageSequence createForVillager(@Nonnull Font font,
                                                     @Nonnull PageBackgroundDeal backgroundDeal,
                                                     @Nonnull Component villagerName,
                                                     boolean baby) {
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
            BookSpread today = placeholderSpread(Component.translatable("ui.settlements.book.spread.today"), "day", 0,
                    ADULT_DAY_SPREAD_COUNT, backgroundDeal, font);
            BookSpread tomorrow = placeholderSpread(Component.translatable("ui.settlements.book.spread.tomorrow"),
                    "tomorrow", 1, ADULT_DAY_SPREAD_COUNT, backgroundDeal, font);
            daySpreads = List.of(today, tomorrow);
        }
        BookSpread goods = placeholderSpread(BookChapter.GOODS.getName(), "goods", 0, 1, backgroundDeal, font);

        return new BookPageSequence(Map.of(
                BookChapter.PERSONA, List.of(persona),
                BookChapter.TALENTS, List.of(talents),
                BookChapter.DAY, daySpreads,
                BookChapter.GOODS, List.of(goods)),
                List.of(identity, aroundTheVillage, nature));
    }

    /**
     * The chapter's spreads in reading order.
     */
    public List<BookSpread> getSpreads(@Nonnull BookChapter chapter) {
        return this.spreadsByChapter.get(chapter);
    }

    /**
     * Shows the facts on each page built from them.
     *
     * @param facts the villager's facts to display, any of whose groups may be missing
     */
    void showFacts(@Nonnull VillagerBookFacts facts) {
        for (NodeTreePage page : this.pagesShowingValues) {
            page.showFacts(facts);
        }
    }

    /**
     * Builds a spread of headed placeholders and assigns its backgrounds left before right.
     * Reserves the turn row on each page that carries an arrow.
     *
     * @param placeholderKeyStem the part of the heading key between the placeholder prefix and .left or .right
     * @param spreadIndex        the zero-based spread index, less than spreadCount
     * @param spreadCount        the positive number of spreads in the chapter
     */
    private static BookSpread placeholderSpread(@Nonnull Component name,
                                                @Nonnull String placeholderKeyStem,
                                                int spreadIndex,
                                                int spreadCount,
                                                @Nonnull PageBackgroundDeal backgroundDeal,
                                                @Nonnull Font font) {
        BookPage leftPage = headedPlaceholderPage(PLACEHOLDER_KEY_PREFIX + placeholderKeyStem + ".left", PageSide.LEFT,
                columnFootOf(PageSide.LEFT, spreadIndex, spreadCount), backgroundDeal, font);
        BookPage rightPage = headedPlaceholderPage(PLACEHOLDER_KEY_PREFIX + placeholderKeyStem + ".right",
                PageSide.RIGHT, columnFootOf(PageSide.RIGHT, spreadIndex, spreadCount), backgroundDeal, font);
        return BookSpread.builder()
                .name(name)
                .leftPage(leftPage)
                .rightPage(rightPage)
                .build();
    }

    /**
     * The exclusive bottom y-coordinate of the column, shortened on the side that carries a page-turn arrow.
     */
    private static int columnFootOf(@Nonnull PageSide side, int spreadIndex, int spreadCount) {
        if (PageTurnArrow.carriedBy(side, spreadIndex, spreadCount) == null) {
            return PageColumn.BOTTOM;
        }
        return PageColumn.BOTTOM_ABOVE_TURN_ROW;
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
