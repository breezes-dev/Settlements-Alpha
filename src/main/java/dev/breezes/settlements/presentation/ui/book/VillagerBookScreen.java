package dev.breezes.settlements.presentation.ui.book;

import com.mojang.blaze3d.platform.Window;
import com.mojang.datafixers.util.Either;
import dev.breezes.settlements.infrastructure.network.features.ui.sync.UiChannel;
import dev.breezes.settlements.presentation.ui.sync.UiClientState;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import lombok.Getter;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Input screen for the villager book, with tooltips and a reason below the book while its pages are unavailable.
 * It closes when the book releases input and sends heartbeats for the attached server session while open.
 */
@ClientSide
public final class VillagerBookScreen extends Screen {

    /**
     * The desired gap below the resting book and the minimum gap above the screen's bottom edge, in GUI pixels.
     */
    private static final int UNAVAILABLE_LINE_GAP = 6;

    private static final int UNAVAILABLE_LINE_COLOR = 0xFFFFFFFF;

    private final VillagerBookClientState bookState;
    private final UiClientState uiClientState;

    /**
     * The entity ID of the villager whose book this is.
     */
    @Getter
    private final int villagerEntityId;

    /**
     * The ID of this book's session request.
     */
    private final long openRequestId;

    private final boolean villagerBaby;

    /**
     * The attached server session ID. Zero while no session is attached.
     */
    @Getter
    private long sessionId;

    /**
     * The server's terminal unavailability reason key. Null while no such reason is recorded.
     */
    @Nullable
    private String channelUnavailableReasonKey;
    private boolean channelStale;
    private boolean channelLiveFactsArrived;

    /**
     * The page state last used to update the unavailable line. Null before the first render.
     */
    @Nullable
    private BookPageState pageStateShown;

    /**
     * The unavailable reason in visual order. Null when there is no unavailable reason to draw.
     */
    @Nullable
    private FormattedCharSequence unavailableLine;

    /**
     * The unavailable line's width in GUI pixels. Meaningful only while the line is present.
     */
    private int unavailableLineWidth;

    /**
     * The book's open spread at the last render. Null before the first render and while no book is visible.
     */
    @Nullable
    private BookSpread openSpreadAtLastRender;

    /**
     * @param openRequestId the positive ID of the pending request for this book
     * @param villagerBaby  whether the villager is a baby on the client when the screen opens
     */
    public VillagerBookScreen(@Nonnull Component villagerName,
                              int villagerEntityId,
                              long openRequestId,
                              boolean villagerBaby,
                              @Nonnull VillagerBookClientState bookState,
                              @Nonnull UiClientState uiClientState) {
        super(villagerName);
        this.villagerEntityId = villagerEntityId;
        this.openRequestId = openRequestId;
        this.villagerBaby = villagerBaby;
        this.bookState = bookState;
        this.uiClientState = uiClientState;
    }

    /**
     * Attaches the given server session. Replacing a previously attached session clears the book's Day, Goods,
     * and Pets facts, so the old session's are never shown as current. Requires the render thread.
     *
     * @param sessionId a positive server session ID associated with this book's villager
     */
    public void attachSession(long sessionId) {
        if (this.sessionId > 0 && this.sessionId != sessionId) {
            this.bookState.clearSessionFacts();
        }
        this.sessionId = sessionId;
    }

    /**
     * Opens a book, replacing one still leaving, unless a book already holds input through this screen, which keeps
     * it.
     */
    @Override
    public void added() {
        // Setting the open screen again runs added a second time, with no removed before it
        if (this.bookState.holdsInput()) {
            return;
        }
        // Runs before init, so the screen's own minecraft and font are not set yet
        this.bookState.open(Minecraft.getInstance().font, this.getTitle(), this.villagerBaby);
    }

    /**
     * Sends the book into its close-out, then closes the screen, so input returns at once while the book plays it out.
     */
    @Override
    public void onClose() {
        this.bookState.requestEscape();
        super.onClose();
    }

    /**
     * Requests closure of any attached session, clears this book's request if it is still pending, and releases book
     * input. An exit animation already in progress continues.
     */
    @Override
    public void removed() {
        // Clearing by ID preserves a newer request that may already be pending
        this.uiClientState.clearPendingOpen(this.openRequestId);
        if (this.sessionId > 0) {
            this.uiClientState.closeSession(UiChannel.VILLAGER_BOOK, this.sessionId);
            this.sessionId = 0L;
        }
        // Closing through onClose leaves the book leaving; a screen replacing this one reaches here without it
        this.bookState.forgetUnlessLeaving();
    }

    @Override
    public void tick() {
        this.uiClientState.tickHeartbeatIfNeeded(this.sessionId);
        // Refresh the facts read on the client before changing availability so newly available pages show current values
        ClientLevel level = this.minecraft.level;
        if (level != null && level.getEntity(this.villagerEntityId) instanceof Villager villager) {
            this.bookState.refreshSyncedFacts(villager);
        }
        this.bookState.refreshFindablePets();
        this.followChannelPageState();
        // A clasp close gives input back once it has fastened the book, which then drops away without the screen, and a
        // click on a page that closes the book only once the book is gone
        if (!this.bookState.holdsInput()) {
            this.onClose();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /**
     * Draws nothing. The main target already holds the book, which vanilla's background would blur and darken.
     */
    @Override
    public void renderBackground(@Nonnull GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(@Nonnull GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.bookState.updateHoverUnderCursor();
        BookPageState pageState = this.bookState.getPageState();
        if (pageState != this.pageStateShown) {
            this.showPageState(pageState);
        }
        this.narrateOpenSpreadChange();
        FormattedCharSequence unavailableLine = this.unavailableLine;
        if (unavailableLine != null) {
            this.drawUnavailableLine(guiGraphics, unavailableLine);
        }
        ItemStack hoverItem = this.bookState.getHoverItem();
        Component hoverText = this.bookState.getHoverText();
        Component advancedHoverText = this.minecraft.options.advancedItemTooltips
                ? this.bookState.getAdvancedHoverText() : null;
        if (hoverItem != null) {
            this.drawItemTooltip(guiGraphics, hoverItem, hoverText, advancedHoverText, mouseX, mouseY);
        } else if (hoverText != null) {
            this.setTooltipForNextRenderPass(withAdvancedHoverText(hoverText, advancedHoverText));
        }
    }

    /**
     * Draws the item's own tooltip, with the hover text and then the advanced hover text after its lines. An item
     * whose tooltip has no lines shows the hover text, with the advanced hover text after it, or nothing when there is
     * no hover text. The advanced hover text never makes a box of its own.
     *
     * @param advancedHoverText the text to end the box with, or null when advanced tooltips are off or there is none
     */
    private void drawItemTooltip(@Nonnull GuiGraphics guiGraphics,
                                 @Nonnull ItemStack item,
                                 @Nullable Component hoverText,
                                 @Nullable Component advancedHoverText,
                                 int mouseX,
                                 int mouseY) {
        List<Component> itemLines = getTooltipFromItem(this.minecraft, item);
        // An item can hide its lines, or a mod can clear them, while the item still gives an image
        if (itemLines.isEmpty()) {
            if (hoverText != null) {
                this.setTooltipForNextRenderPass(withAdvancedHoverText(hoverText, advancedHoverText));
            }
            return;
        }

        List<Either<FormattedText, TooltipComponent>> elements = new ArrayList<>();
        for (Component itemLine : itemLines) {
            elements.add(Either.left(itemLine));
        }
        // After the item's name, where vanilla's inventory tooltips have it
        item.getTooltipImage().ifPresent(image -> elements.add(1, Either.right(image)));
        if (hoverText != null) {
            this.addSplitLines(elements, hoverText);
        }
        if (advancedHoverText != null) {
            this.addSplitLines(elements, grayedForAdvancedTooltip(advancedHoverText));
        }
        // Passing the item lets tooltip mods recognize it
        guiGraphics.renderComponentTooltipFromElements(this.font, elements, mouseX, mouseY, item);
    }

    /**
     * Adds the text to the tooltip elements one line per element, because each element draws as a single line and a
     * line break inside one would print as a glyph.
     */
    private void addSplitLines(@Nonnull List<Either<FormattedText, TooltipComponent>> elements,
                               @Nonnull Component text) {
        for (FormattedText line : this.font.getSplitter().splitLines(text, Integer.MAX_VALUE, Style.EMPTY)) {
            elements.add(Either.left(line));
        }
    }

    /**
     * Returns the hover text with the advanced hover text on a line after it, or the hover text itself when there is
     * no advanced text.
     */
    private static Component withAdvancedHoverText(@Nonnull Component hoverText,
                                                   @Nullable Component advancedHoverText) {
        if (advancedHoverText == null) {
            return hoverText;
        }
        // The tooltip's line splitting breaks the text at the newline
        return Component.empty()
                .append(hoverText)
                .append("\n")
                .append(grayedForAdvancedTooltip(advancedHoverText));
    }

    /**
     * Returns a copy of the text in the dark gray vanilla ends an item's tooltip with its id in.
     */
    private static Component grayedForAdvancedTooltip(@Nonnull Component advancedHoverText) {
        return advancedHoverText.copy().withStyle(ChatFormatting.DARK_GRAY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // Only the left button, as vanilla's widgets take
        return button == GLFW.GLFW_MOUSE_BUTTON_LEFT && this.bookState.clickUnderCursor();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        // Nothing on the book scrolls sideways, so a purely horizontal gesture is left unclaimed
        if (scrollY == 0.0) {
            return false;
        }
        return this.bookState.scrollRestingPageUnderCursor(scrollY);
    }

    /**
     * The book's narration title, including the unavailable reason when present. It names the destination during a
     * turn or riffle and includes the spread name in chapters with multiple spreads.
     */
    @Override
    public Component getNarrationMessage() {
        return this.bookState.getNarrationTitle(this.getTitle());
    }

    /**
     * Narrates the part under the cursor as last found, in place of vanilla's widget search; the screen holds no
     * widgets.
     */
    @Override
    protected void updateNarratedWidget(@Nonnull NarrationElementOutput narrationElementOutput) {
        this.bookState.getHoveredNarration().ifPresent(
                hoveredNarration -> narrationElementOutput.nest().add(NarratedElementType.TITLE, hoveredNarration));
    }

    /**
     * Leaves out vanilla's usage line, which describes keyboard navigation the book does not have.
     */
    @Override
    protected boolean shouldNarrateNavigation() {
        return false;
    }

    /**
     * Returns whether the key press was handled. Requests a close and returns true for Escape. Returns false otherwise.
     */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // Keep Tab and the arrow keys from moving focus within the book
        if (keyCode != GLFW.GLFW_KEY_ESCAPE) {
            return false;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /**
     * Updates the book's page state from the channel. A server unavailability reason takes precedence over an overdue
     * open response or heartbeat acknowledgment. Heartbeat staleness clears when acknowledgments for the attached
     * session resume. Without a server reason or staleness, the book is available once its first live facts arrive and
     * loading until then.
     */
    private void followChannelPageState() {
        String unavailableReasonKey = null;
        boolean stale = false;
        if (this.uiClientState.isSessionTerminalUnavailable()) {
            unavailableReasonKey = this.uiClientState.getUnavailableReasonKey();
        } else if (this.sessionId > 0) {
            // Use heartbeat acknowledgments for liveness because unchanged data produces no further snapshots
            stale = this.uiClientState.isHeartbeatAckStale(this.sessionId);
        } else {
            stale = this.uiClientState.isPendingOpenStale(this.openRequestId);
        }
        boolean liveFactsArrived = this.bookState.getLatestFacts().liveFacts() != null;
        // Reuse the page state while its inputs are unchanged to avoid allocating on every tick
        if (stale == this.channelStale
                && liveFactsArrived == this.channelLiveFactsArrived
                && Objects.equals(unavailableReasonKey, this.channelUnavailableReasonKey)) {
            return;
        }

        this.channelStale = stale;
        this.channelLiveFactsArrived = liveFactsArrived;
        this.channelUnavailableReasonKey = unavailableReasonKey;
        if (unavailableReasonKey != null) {
            this.bookState.setPageState(BookPageState.unavailable(Component.translatable(unavailableReasonKey)));
        } else if (stale) {
            this.bookState.setPageState(BookPageState.unavailableBecauseStale());
        } else {
            this.bookState.setPageState(liveFactsArrived ? BookPageState.AVAILABLE : BookPageState.LOADING);
        }
    }

    /**
     * Updates the unavailable line for the page state and requests immediate narration after the initial update.
     */
    private void showPageState(@Nonnull BookPageState pageState) {
        boolean firstFrame = this.pageStateShown == null;
        this.pageStateShown = pageState;
        Component unavailableReason = pageState.unavailableReason();
        if (unavailableReason == null) {
            this.unavailableLine = null;
        } else {
            this.unavailableLine = unavailableReason.getVisualOrderText();
            this.unavailableLineWidth = this.font.width(this.unavailableLine);
        }
        // The opening announcement covers the initial page state, and a book that is gone leaves no pages to announce
        if (firstFrame || this.bookState.getOpenSpread() == null) {
            return;
        }
        // Vanilla says only the entries that changed, so the title repeats only when the reason comes, goes, or changes
        this.triggerImmediateNarration(true);
    }

    /**
     * Requests immediate narration when the open spread differs from the last render's. Requests none for a book's
     * first spread or once no book is visible.
     */
    private void narrateOpenSpreadChange() {
        BookSpread previousSpread = this.openSpreadAtLastRender;
        BookSpread openSpread = this.bookState.getOpenSpread();
        if (openSpread == previousSpread) {
            return;
        }

        this.openSpreadAtLastRender = openSpread;
        // Vanilla schedules narration only after input, and a book can turn back from an unavailable spread without any
        if (previousSpread != null && openSpread != null) {
            this.triggerImmediateNarration(true);
        }
    }

    /**
     * Draws the unavailable line centered horizontally below the resting book. Moves the line up when needed to leave
     * room above the bottom of the screen.
     * <p>
     * Allocates nothing beyond vanilla's text drawing.
     *
     * @param unavailableLine the cached line, whose cached width centers it
     */
    private void drawUnavailableLine(@Nonnull GuiGraphics guiGraphics, @Nonnull FormattedCharSequence unavailableLine) {
        Window window = this.minecraft.getWindow();
        // Unrounded GUI dimensions keep the text centered on the book at every window size
        double guiWidth = window.getWidth() / window.getGuiScale();
        double guiHeight = window.getHeight() / window.getGuiScale();
        int left = (int) Math.round((guiWidth - this.unavailableLineWidth) / 2.0);
        int top = Math.min(Mth.ceil(this.bookState.getRestingBookBottomGuiY()) + UNAVAILABLE_LINE_GAP,
                Mth.floor(guiHeight) - UNAVAILABLE_LINE_GAP - this.font.lineHeight);
        guiGraphics.drawString(this.font, unavailableLine, left, top, UNAVAILABLE_LINE_COLOR, true);
    }

}
