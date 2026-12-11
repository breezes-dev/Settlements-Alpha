package dev.breezes.settlements.presentation.ui.pages;

import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.client.gui.Font;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * A container with independently positioned layers. Its bounds enclose all layers and start at the container's top.
 * Layers draw in insertion order. Hit testing and wheel lookup take the first result in reverse insertion order.
 * <p>
 * Keep each layer's drawn and interactive areas separate from those of other layers. Unused layout space can overlap.
 */
@ClientSide
public final class PageLayersNode extends PageNode {

    /**
     * Marks a layer that starts at the container's own top.
     */
    private static final int AT_CONTAINER_TOP = -1;

    private final PageNode[] layers;

    /**
     * The fixed page y-coordinate for each corresponding layer, or AT_CONTAINER_TOP.
     */
    private final int[] pageTops;

    private PageLayersNode(@Nonnull PageNode[] layers, @Nonnull int[] pageTops, int left, int width) {
        super(left, width);
        this.layers = layers;
        this.pageTops = pageTops;
    }

    /**
     * Creates a builder with no layers yet.
     */
    public static Builder layers() {
        return new Builder();
    }

    /**
     * @throws IllegalStateException if a layer's fixed page y-coordinate lies above the container's top
     */
    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        int bottom = top;
        for (int layerIndex = 0; layerIndex < this.layers.length; layerIndex++) {
            int layerTop = this.pageTops[layerIndex] == AT_CONTAINER_TOP ? top : this.pageTops[layerIndex];
            Validate.validState(layerTop >= top, "A layer at page y %d lies above its container's top %d", layerTop,
                    top);
            PageNode layer = this.layers[layerIndex];
            layer.layOut(font, layerTop);
            bottom = Math.max(bottom, layerTop + layer.getHeight());
        }
        return bottom - top;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        // An item icon can occlude a later layer because item rendering writes depth
        for (PageNode layer : this.layers) {
            layer.draw(canvas, font);
        }
    }

    @Nullable
    @Override
    public PageHit hitTestAt(int pageX, int pageY) {
        if (!this.contains(pageX, pageY)) {
            return null;
        }
        for (int layerIndex = this.layers.length - 1; layerIndex >= 0; layerIndex--) {
            PageHit hit = this.layers[layerIndex].hitTestAt(pageX, pageY);
            if (hit != null) {
                return hit;
            }
        }
        return null;
    }

    @Nullable
    @Override
    public PageTextBlockNode findScrollingBlockAt(int pageX, int pageY) {
        if (!this.contains(pageX, pageY)) {
            return null;
        }
        for (int layerIndex = this.layers.length - 1; layerIndex >= 0; layerIndex--) {
            PageTextBlockNode block = this.layers[layerIndex].findScrollingBlockAt(pageX, pageY);
            if (block != null) {
                return block;
            }
        }
        return null;
    }

    @Override
    public void keepScrollFrom(@Nonnull PageNode previous) {
        if (!(previous instanceof PageLayersNode previousLayers)
                || previousLayers.layers.length != this.layers.length) {
            return;
        }
        for (int layerIndex = 0; layerIndex < this.layers.length; layerIndex++) {
            this.layers[layerIndex].keepScrollFrom(previousLayers.layers[layerIndex]);
        }
    }

    /**
     * Gathers a container's layers in drawing order.
     */
    public static final class Builder {

        private final List<PageNode> layers = new ArrayList<>();
        private final IntArrayList pageTops = new IntArrayList();

        private Builder() {
        }

        /**
         * Adds a layer that starts at the container's top, wherever the container is laid out.
         */
        public Builder atContainerTop(@Nonnull PageNode layer) {
            return this.add(AT_CONTAINER_TOP, layer);
        }

        /**
         * Adds a layer that starts at a fixed page y-coordinate.
         *
         * @param pageTop a nonnegative page y-coordinate at or below the container's eventual top
         * @throws IllegalArgumentException if pageTop is negative
         */
        public Builder atPageTop(int pageTop, @Nonnull PageNode layer) {
            Validate.isTrue(pageTop >= 0, "pageTop must be at least 0, was %d", pageTop);
            return this.add(pageTop, layer);
        }

        /**
         * @throws IllegalStateException if no layer was added
         */
        public PageLayersNode build() {
            Validate.validState(!this.layers.isEmpty(), "A layers node needs at least one layer");
            int left = Integer.MAX_VALUE;
            int right = Integer.MIN_VALUE;
            for (PageNode layer : this.layers) {
                left = Math.min(left, layer.getLeft());
                right = Math.max(right, layer.getLeft() + layer.getWidth());
            }
            return new PageLayersNode(this.layers.toArray(new PageNode[0]), this.pageTops.toIntArray(), left,
                    right - left);
        }

        private Builder add(int pageTop, @Nonnull PageNode layer) {
            Validate.notNull(layer, "A layer must not be null");
            this.layers.add(layer);
            this.pageTops.add(pageTop);
            return this;
        }

    }

}
