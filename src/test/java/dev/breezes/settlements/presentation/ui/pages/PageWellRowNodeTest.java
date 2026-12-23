package dev.breezes.settlements.presentation.ui.pages;

import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PageWellRowNodeTest {

    private static final int ROW_TOP = 40;
    private static final int X_IN_WELL = PageColumn.LEFT + 5;

    private final Font font = Mockito.mock(Font.class);
    private final TestRowNode wellContent = new TestRowNode(PageColumn.LEFT, PageWellRowNode.WELL_SIZE, 16);

    @Test
    void hoverText_endsWithTheClickHint_afterADetailCutToFit() {
        // Arrange
        Mockito.when(this.font.width(Mockito.anyString()))
                .thenAnswer(invocation -> invocation.<String>getArgument(0).length());
        String wideDetail = "9".repeat(PageColumn.ROW_CONTENT_RIGHT + 1);
        PageWellRowNode.Line detail = PageWellRowNode.Line.builder().text(Component.literal(wideDetail)).build();

        // Act
        PageWellRowNode row = this.laidOutRow(this.aRow().detail(detail).clickHint(Component.literal("hint")));

        // Assert
        assertEquals(wideDetail + "\nhint", row.hitTestAt(X_IN_WELL, ROW_TOP).hoverText().getString());
    }

    @Test
    void rowWithNothingToAdd_hasNoHoverTextAndNoClick() {
        // Act
        PageHit hit = this.laidOutRow(this.aRow()).hitTestAt(X_IN_WELL, ROW_TOP);

        // Assert
        assertNull(hit.hoverText());
        assertNull(hit.click());
    }

    private PageWellRowNode.PageWellRowNodeBuilder aRow() {
        return PageWellRowNode.builder()
                .wellContent(this.wellContent)
                .label(PageWellRowNode.Line.builder().text(Component.empty()).build())
                .narration(Component.empty());
    }

    private PageWellRowNode laidOutRow(PageWellRowNode.PageWellRowNodeBuilder builder) {
        PageWellRowNode row = builder.build();
        row.layOut(this.font, ROW_TOP);
        return row;
    }

}
