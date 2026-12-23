package dev.breezes.settlements.presentation.ui.book;

import lombok.Getter;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

import javax.annotation.Nonnull;

/**
 * One rectangle the cursor can be over while the book rests, in the scene's frame: its own frame spans (0, 0) to
 * (width, height) in the plane z 0. A slot is written again in place by {@link BookPickTargets#add}, so a rebuild
 * allocates nothing.
 */
@Getter
final class BookPickTarget {

    /**
     * What the rectangle belongs to.
     */
    enum Kind {

        /**
         * A resting page. The index is the page's side's ordinal.
         */
        PAGE,

        /**
         * A page-turn arrow on a resting page. The index is the arrow's ordinal.
         */
        ARROW,

        /**
         * A chapter's ribbon. The index is the chapter's zero-based position in reading order.
         */
        RIBBON,

        /**
         * The open strap and clasp plate. The index is 0.
         */
        CLASP

    }

    private Kind kind = Kind.PAGE;
    private int index;

    /**
     * Whether clicking the rectangle itself does something. A page's does not, though what lies on the page can take a
     * click of its own.
     */
    private boolean clickable;

    /**
     * The rectangle's frame to the scene's frame.
     */
    private final Matrix4f localToScene = new Matrix4f();

    private float width;
    private float height;

    void set(@Nonnull Kind kind,
             int index,
             boolean clickable,
             @Nonnull Matrix4fc localToScene,
             float width,
             float height) {
        this.kind = kind;
        this.index = index;
        this.clickable = clickable;
        this.localToScene.set(localToScene);
        this.width = width;
        this.height = height;
    }

}
