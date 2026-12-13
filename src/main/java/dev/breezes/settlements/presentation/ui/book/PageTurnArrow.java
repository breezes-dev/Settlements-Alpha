package dev.breezes.settlements.presentation.ui.book;

import dev.breezes.settlements.presentation.ui.pages.PageColumn;
import dev.breezes.settlements.presentation.ui.pages.PageSide;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import lombok.Getter;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * An arrow that turns one spread within the open chapter. It lies in the turn row at the column corner farthest from
 * the gutter.
 */
@ClientSide
enum PageTurnArrow {

    BACK(PageSide.LEFT, -1, ResourceLocationUtil.mod("book/page_backward"),
            ResourceLocationUtil.mod("book/page_backward_highlighted"),
            ResourceLocationUtil.mod("book/page_backward_disabled")),
    FORWARD(PageSide.RIGHT, 1, ResourceLocationUtil.mod("book/page_forward"),
            ResourceLocationUtil.mod("book/page_forward_highlighted"),
            ResourceLocationUtil.mod("book/page_forward_disabled"));

    /**
     * The arrow's width in GUI pixels, matching the vanilla book widget.
     */
    static final int WIDTH = 23;

    /**
     * The arrow's height in GUI pixels, matching the vanilla book widget.
     */
    static final int HEIGHT = 13;

    /**
     * The y-coordinate of the arrow's top edge in page pixels. Its bottom edge aligns with the full column's bottom.
     */
    private static final int PAGE_TOP = PageColumn.BOTTOM - HEIGHT;

    /**
     * The offset along the page's outward normal in GUI pixels, small enough to look flush and large enough to avoid
     * depth fighting.
     */
    private static final float OFF_PAGE = 0.06F;

    /**
     * How many spreads the arrow turns, signed toward later spreads.
     */
    private final int spreadStep;

    /**
     * The arrow's left edge in page-local GUI px.
     */
    private final int pageLeft;

    /**
     * The GUI sprite for the arrow at rest.
     */
    @Getter
    private final ResourceLocation restingSprite;

    /**
     * The GUI sprite for the arrow under the cursor.
     */
    @Getter
    private final ResourceLocation highlightedSprite;

    /**
     * The GUI sprite for the arrow while the spread it turns to cannot be opened.
     */
    @Getter
    private final ResourceLocation disabledSprite;

    /**
     * @param side the side of the gutter its page lies on
     */
    PageTurnArrow(@Nonnull PageSide side,
                  int spreadStep,
                  @Nonnull ResourceLocation restingSprite,
                  @Nonnull ResourceLocation highlightedSprite,
                  @Nonnull ResourceLocation disabledSprite) {
        this.spreadStep = spreadStep;
        this.pageLeft = side == PageSide.LEFT ? PageColumn.LEFT : PageColumn.LEFT + PageColumn.WIDTH - WIDTH;
        this.restingSprite = restingSprite;
        this.highlightedSprite = highlightedSprite;
        this.disabledSprite = disabledSprite;
    }

    /**
     * The arrow a spread's page carries. A left page carries a back arrow if a previous spread exists, and a right
     * page carries a forward arrow if a later spread exists.
     *
     * @param side        the page's side of the gutter
     * @param spreadIndex the zero-based spread index, less than spreadCount
     * @param spreadCount the positive number of spreads in the chapter
     * @return the arrow, or null where the page carries none
     */
    @Nullable
    static PageTurnArrow carriedBy(@Nonnull PageSide side, int spreadIndex, int spreadCount) {
        if (side == PageSide.RIGHT && spreadIndex < spreadCount - 1) {
            return FORWARD;
        }
        if (side == PageSide.LEFT && spreadIndex > 0) {
            return BACK;
        }
        return null;
    }

    /**
     * The zero-based index of the adjacent spread in the arrow's direction.
     *
     * @param spreadIndex the zero-based index of the spread that carries this arrow
     */
    int spreadIndexTurnedTo(int spreadIndex) {
        return spreadIndex + this.spreadStep;
    }

    /**
     * Places the arrow above the visible page face. Writes the transform from arrow-local GUI pixels to the same
     * coordinate space as the page transform. The arrow's origin is its top-left corner.
     *
     * @param pageFrame   the page transform, with x right, y down, and z pointing out of the visible face
     * @param destination the matrix to overwrite
     * @return the destination
     */
    Matrix4f placeOnPage(@Nonnull Matrix4fc pageFrame, @Nonnull Matrix4f destination) {
        return destination.set(pageFrame).translate(this.pageLeft, PAGE_TOP, OFF_PAGE);
    }

}
