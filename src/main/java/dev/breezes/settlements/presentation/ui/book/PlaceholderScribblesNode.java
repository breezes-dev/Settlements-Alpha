package dev.breezes.settlements.presentation.ui.book;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.breezes.settlements.presentation.ui.pages.PageCanvas;
import dev.breezes.settlements.presentation.ui.pages.PageColumn;
import dev.breezes.settlements.presentation.ui.pages.PageInks;
import dev.breezes.settlements.presentation.ui.pages.PageNode;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.RandomUtil;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Objects;
import java.util.Random;

/**
 * A placeholder that fills the column with scribbles from the node's top to the supplied bottom boundary. The
 * randomly generated scribbles stay fixed unless the node's top changes.
 */
@ClientSide
final class PlaceholderScribblesNode extends PageNode {

    private static final int LINE_HEIGHT = 9;

    /**
     * How far below a scribble line's top its lowest pixel may reach; a line is drawn only while that stays within the
     * content column.
     */
    private static final int SCRIBBLE_INK_DEPTH = 7;
    private static final int SCRIBBLE_LINE_RIGHT = 156;
    private static final float SHORT_LINE_CHANCE = 0.25F;
    /**
     * The most a short line falls short of the line's right end, in px.
     */
    private static final int SHORT_LINE_MAX_CUT = 90;
    /**
     * The most any other line falls short of the line's right end, in px.
     */
    private static final int LONG_LINE_MAX_CUT = 24;
    private static final int WORD_MIN_WIDTH = 8;
    /**
     * How many widths a word may take, from the minimum up.
     */
    private static final int WORD_WIDTH_CHOICES = 18;
    private static final int WORD_GAP = 4;
    /**
     * The least room left on a line for another word to start.
     */
    private static final int MIN_ROOM_FOR_WORD = 7;
    private static final int STROKE_OFFSET_FROM_LINE_TOP = 4;
    private static final double STROKE_WAVE_FREQUENCY = 0.9;
    private static final double STROKE_WAVE_AMPLITUDE = 1.4;
    private static final double STROKE_WAVE_PHASE_RANGE = 6.28;
    private static final float DOUBLED_PIXEL_CHANCE = 0.18F;

    private final int columnFoot;

    /**
     * Each scribble pixel's x in the high 16 bits and y in the low 16, in page-local GUI px; null before layout.
     */
    @Nullable
    private int[] scribblePixels;

    /**
     * The top the scribbles were laid out from; meaningful only once they are laid out.
     */
    private int scribblesTop;

    /**
     * @param columnFoot the exclusive bottom y-coordinate in page pixels, at or below the node's layout top
     */
    PlaceholderScribblesNode(int columnFoot) {
        super(PageColumn.LEFT, PageColumn.WIDTH);
        this.columnFoot = columnFoot;
    }

    @Override
    protected int layOutContent(@Nonnull Font font, int top) {
        if (this.scribblePixels == null || top != this.scribblesTop) {
            this.scribblePixels = layOutScribbles(top, this.columnFoot, RandomUtil.RANDOM);
            this.scribblesTop = top;
        }
        return this.columnFoot - top;
    }

    @Override
    public void draw(@Nonnull PageCanvas canvas, @Nonnull Font font) {
        int[] pixels = Objects.requireNonNull(this.scribblePixels, "The scribbles are drawn before layout");
        // One batch for every pixel, where a fill per pixel would draw each on its own
        VertexConsumer vertices = canvas.bufferSource().getBuffer(RenderType.gui());
        Matrix4f pose = canvas.pose().last().pose();
        for (int packedPixel : pixels) {
            int x = packedPixel >>> 16;
            int y = packedPixel & 0xFFFF;
            vertices.addVertex(pose, x, y, 0.0F).setColor(PageInks.SECONDARY);
            vertices.addVertex(pose, x, y + 1, 0.0F).setColor(PageInks.SECONDARY);
            vertices.addVertex(pose, x + 1, y + 1, 0.0F).setColor(PageInks.SECONDARY);
            vertices.addVertex(pose, x + 1, y, 0.0F).setColor(PageInks.SECONDARY);
        }
        canvas.flush();
    }

    /**
     * Lays out lines of wavy, one-pixel strokes. Each line ends a random distance before the column's right edge.
     * Returns no pixels if the vertical space cannot hold a line.
     *
     * @param firstLineTop the y-coordinate of the first line's top in page pixels
     * @param columnFoot   the exclusive bottom y-coordinate in page pixels
     * @param random       the source of the scribbles' cosmetic variation
     * @return the packed pixel coordinates in drawing order
     */
    static int[] layOutScribbles(int firstLineTop, int columnFoot, @Nonnull Random random) {
        IntArrayList pixels = new IntArrayList();
        for (int lineTop = firstLineTop; lineTop + SCRIBBLE_INK_DEPTH <= columnFoot; lineTop += LINE_HEIGHT) {
            float lineCut = random.nextFloat();
            int maxCut = random.nextFloat() < SHORT_LINE_CHANCE ? SHORT_LINE_MAX_CUT : LONG_LINE_MAX_CUT;
            int lineRight = SCRIBBLE_LINE_RIGHT - (int) Math.floor(lineCut * maxCut);

            int wordLeft = PageColumn.TEXT_LEFT;
            while (wordLeft + MIN_ROOM_FOR_WORD <= lineRight) {
                int wordRight = Math.min(lineRight, wordLeft + WORD_MIN_WIDTH + random.nextInt(WORD_WIDTH_CHOICES));
                double wavePhase = random.nextDouble() * STROKE_WAVE_PHASE_RANGE;
                for (int x = wordLeft; x < wordRight; x++) {
                    int y = lineTop + STROKE_OFFSET_FROM_LINE_TOP
                            + (int) Math.round(Math.sin(x * STROKE_WAVE_FREQUENCY + wavePhase) * STROKE_WAVE_AMPLITUDE);
                    pixels.add(x << 16 | y);
                    if (random.nextFloat() < DOUBLED_PIXEL_CHANCE) {
                        pixels.add(x << 16 | y - 1);
                    }
                }
                wordLeft = wordRight + WORD_GAP;
            }
        }
        return pixels.toIntArray();
    }

}
