/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */

package ken.mizoguch.ladders;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;
import org.apache.fontbox.ttf.TrueTypeCollection;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

/**
 * draw the ladders of the editor in a pdf file : the ladders are taken from the json
 * representation saved by the editor, so the drawing does not need the nodes of the editor
 * nor the state of the ladder ; only the name of the file of the ladder is needed for the
 * header of the pages
 *
 * @author mizoguch-ken
 */
class LadderPdfExporter {

    private static final DateTimeFormatter FOOTER_TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final LadderJson ladderJson_;
    private final String ladderFileName_;
    private final CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap_;
    private final LadderPdfOptions options_;

    LadderPdfExporter(LadderJson ladderJson, String ladderFileName,
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap) {
        this(ladderJson, ladderFileName, commentMap, LadderPdfOptions.DEFAULT);
    }

    LadderPdfExporter(LadderJson ladderJson, String ladderFileName,
            CopyOnWriteArrayList<ConcurrentHashMap<String, String>> commentMap,
            LadderPdfOptions options) {
        ladderJson_ = ladderJson;
        ladderFileName_ = ladderFileName;
        commentMap_ = commentMap;
        options_ = (options != null) ? options : LadderPdfOptions.DEFAULT;
    }

    /**
     * comment of an address of a ladder : the comments of the editor are given to the
     * exporter, so the drawing does not need the editor of the ladders
     *
     * @param index of a ladder
     * @param address
     * @return the comment of the address, null when the address has no comment
     */
    private String getComment(int index, String address) {
        if ((address == null) || (commentMap_ == null) || (index < 0) || (index >= commentMap_.size())) {
            return null;
        }
        return commentMap_.get(index).get(address);
    }

    private static String sanitizeForFont(PDFont font, String text) {
        if (text == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(text.length());
        for (int offset = 0; offset < text.length(); ) {
            int cp = text.codePointAt(offset);
            int count = Character.charCount(cp);
            if ((cp == '\r') || (cp == '\n') || (cp == '\t')) {
                sb.append(' ');
            } else if (!Character.isISOControl(cp)) {
                String cpStr = text.substring(offset, offset + count);
                if (font == null) {
                    sb.append(cpStr);
                } else {
                    try {
                        font.encode(cpStr);
                        sb.append(cpStr);
                    } catch (IllegalArgumentException | IOException ex) {
                        sb.append('?');
                    }
                }
            }
            offset += count;
        }
        return sb.toString();
    }

    private static float measureTextWidth(PDFont font, float fontSize, String text) throws IOException {
        if ((text == null) || text.isEmpty()) {
            return 0f;
        }
        return font.getStringWidth(text) / 1000f * fontSize;
    }

    private static String truncateToWidth(PDFont font, float fontSize, String text, float maxWidth)
            throws IOException {
        if ((text == null) || text.isEmpty() || (maxWidth <= 0f)) {
            return "";
        }
        if (measureTextWidth(font, fontSize, text) <= maxWidth) {
            return text;
        }
        StringBuilder sb = new StringBuilder(text.length());
        float width = 0f;
        for (int offset = 0; offset < text.length(); ) {
            int cp = text.codePointAt(offset);
            int count = Character.charCount(cp);
            String ch = text.substring(offset, offset + count);
            float chWidth = measureTextWidth(font, fontSize, ch);
            if ((width + chWidth) > maxWidth) {
                break;
            }
            sb.append(ch);
            width += chWidth;
            offset += count;
        }
        return sb.toString();
    }

    private static String formatBlockFunction(PDFont font, float fontSize, float maxWidth,
            LadderJsonBlock jsonBlock, int index) throws IOException {
        List<LadderJsonBlock.JsonBlockFunction> functions = jsonBlock.getBlockFunctions();
        if ((functions == null) || (index < 0) || (index >= functions.size())) {
            return "";
        }
        LadderJsonBlock.JsonBlockFunction fn = functions.get(index);
        if (fn == null) {
            return "";
        }
        if (fn.address() != null) {
            return truncateToWidth(font, fontSize, sanitizeForFont(font, fn.address()), maxWidth);
        }
        if ((fn.value() != null) && (fn.radix() != null)) {
            return truncateToWidth(font, fontSize,
                    sanitizeForFont(font, LadderNumber.format(fn.value(), fn.radix())), maxWidth);
        }
        return "";
    }

    private void drawLadderPageHeader(PDPageContentStream contentStream, PDRectangle rectangle, PDFont font,
            float fontSize, float pageShowMinWidth, float pageShowMaxWidth, float pageShowMaxHeight,
            float fontHeight, float gridWidth, float gridSize, float gridSize2, int columnCount,
            String headerText, float gridHeight) throws IOException {
        String fittedHeader = truncateToWidth(font, fontSize, headerText, pageShowMaxWidth - pageShowMinWidth);
        float headerWidth = measureTextWidth(font, fontSize, fittedHeader);
        contentStream.beginText();
        contentStream.newLineAtOffset((rectangle.getWidth() - headerWidth) / 2f, pageShowMaxHeight - fontHeight);
        contentStream.showText(fittedHeader);
        contentStream.endText();

        for (int col = 1; col <= columnCount; col++) {
            String colLabel = String.valueOf(col);
            float colLabelWidth = measureTextWidth(font, fontSize, colLabel);
            contentStream.beginText();
            contentStream.newLineAtOffset(gridWidth + (gridSize * (col - 1)) + gridSize2 - (colLabelWidth / 2f),
                    gridHeight);
            contentStream.showText(colLabel);
            contentStream.endText();
        }
        if (options_.drawGridLines()) {
            drawPageGridBackground(contentStream, gridWidth, gridHeight, gridSize, columnCount,
                    pageShowMinWidth + gridSize, 1f);
        }
    }

    private void drawPageGridBackground(PDPageContentStream contentStream, float gridStartX, float gridStartY,
            float gridSize, int columnCount, float minBottomY, float baseLineWidth) throws IOException {
        if (gridStartY < minBottomY) {
            return;
        }
        int visibleRows = (int) ((gridStartY - minBottomY) / gridSize) + 1;
        if (visibleRows <= 0) {
            return;
        }
        float gridEndX = gridStartX + (gridSize * columnCount);
        float bottomY = gridStartY - (gridSize * visibleRows);

        contentStream.setStrokingColor(0.84f, 0.86f, 0.90f);
        contentStream.setLineWidth(0.35f);
        for (int r = 0; r <= visibleRows; r++) {
            float y = gridStartY - (r * gridSize);
            contentStream.moveTo(gridStartX, y);
            contentStream.lineTo(gridEndX, y);
        }
        for (int c = 1; c <= columnCount; c++) {
            float x = gridStartX + (c * gridSize);
            contentStream.moveTo(x, gridStartY);
            contentStream.lineTo(x, bottomY);
        }
        contentStream.stroke();

        // Power rail on left edge of column 1
        contentStream.setStrokingColor(0.15f, 0.18f, 0.22f);
        contentStream.setLineWidth(1.4f);
        contentStream.moveTo(gridStartX, gridStartY);
        contentStream.lineTo(gridStartX, bottomY);
        contentStream.stroke();

        contentStream.setStrokingColor(0f, 0f, 0f);
        contentStream.setLineWidth(baseLineWidth);
    }

    private PDPage pdfNewPage(PDDocument doc, PDRectangle rectangle) {
        PDPage page = new PDPage(rectangle);
        doc.addPage(page);
        return page;
    }

    private PDPageContentStream pdfPageBeginGrid(PDDocument doc, PDPage page, PDFont font, float fontSize,
            float lineWidth, float marginTop, float marginLeft) throws IOException {
        PDPageContentStream contentStream = new PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND,
                true, true);
        contentStream.setFont(font, fontSize);
        contentStream.setLeading(font.getFontDescriptor().getFontBoundingBox().getHeight() / 1000f * fontSize);
        contentStream.setLineWidth(lineWidth);
        return contentStream;
    }

    private void pdfPageEndGrid(PDPageContentStream contentStream) throws IOException {
        if (contentStream != null) {
            contentStream.close();
        }
    }

    Path export(Path file) {
        if ((file != null) && (ladderJson_ != null)) {
            InputStream fontStream = this.getClass().getClassLoader().getResourceAsStream("font/MyricaM.TTC");
            if (fontStream == null) {
                Console.write(LadderPdfExporter.class.getName(), I18n.get("log.ladder.fontNotFound"), true);
                return null;
            }
            try (InputStream closeFontStream = fontStream;
                    PDDocument doc = new PDDocument();
                    TrueTypeCollection ttc = new TrueTypeCollection(closeFontStream)) {
                PDRectangle rectangle = options_.toRectangle();
                PDPage page;
                PDPageContentStream contentStream = null;
                PDFont font = PDType0Font.load(doc, ttc.getFontByName("MyricaMM"), true);
                float margin = 20f * 72f / 25.4f;
                float fontSize = 7.54f;
                float textWidth, textHeight;
                float gridWidth, gridHeight;
                float fontWidth = font.getFontDescriptor().getFontBoundingBox().getWidth() / 1000f * fontSize;
                float fontHeight = font.getFontDescriptor().getFontBoundingBox().getHeight() / 1000f * fontSize;
                float pageShowMinWidth = margin;
                float pageShowMaxWidth = rectangle.getWidth() - margin;
                float pageShowMinHeight = margin;
                float pageShowMaxHeight = rectangle.getHeight() - margin;
                float lineWidth = 1f;
                float contentsSize = font.getFontDescriptor().getFontBoundingBox().getWidth() / 1000f * fontSize * 4f;

                // the json of the ladders is given to the constructor of the exporter
                List<LadderJsonLadder> jsonLadders = ladderJson_.getLadders();

                String name, address, comment, line, content;
                int index, size, index2, size2, column, row;
                String fileNameHeader = (ladderFileName_ != null) ? sanitizeForFont(font, ladderFileName_) : null;

                size = (jsonLadders == null) ? 0 : jsonLadders.size();
                List<LadderJsonBlock> rawBlocks;
                List<LadderJsonBlock> sortedBlocks;
                LadderJsonBlock jsonBlock;
                try {
                    for (index = 0; index < size; index++) {
                        LadderJsonLadder jsonLadder = jsonLadders.get(index);
                        if (jsonLadder == null) {
                            continue;
                        }
                        int ladderRow = (jsonLadder.getRow() != null) ? jsonLadder.getRow() : 0;
                        int maxAllowedRow = Math.max(1000, ladderRow);
                        rawBlocks = jsonLadder.getBlocks();
                        sortedBlocks = new ArrayList<>();
                        int maxBlockCol = 0;
                        if (rawBlocks != null) {
                            for (LadderJsonBlock candidate : rawBlocks) {
                                if ((candidate == null) || (candidate.getBlock() == null)
                                        || (candidate.getColumnIndex() == null)
                                        || (candidate.getRowIndex() == null)) {
                                    continue;
                                }
                                int colIdx = candidate.getColumnIndex();
                                int rowIdx = candidate.getRowIndex();
                                if ((colIdx <= 0) || (colIdx > 256) || (rowIdx <= 0) || (rowIdx > maxAllowedRow)) {
                                    continue;
                                }
                                try {
                                    LadderBlock.valueOf(candidate.getBlock());
                                } catch (IllegalArgumentException ex) {
                                    continue;
                                }
                                if (colIdx > maxBlockCol) {
                                    maxBlockCol = colIdx;
                                }
                                sortedBlocks.add(candidate);
                            }
                        }
                        int ladderCols = (jsonLadder.getColumn() != null) ? (jsonLadder.getColumn() - 1) : 0;
                        int columnCount = Math.min(256, Math.max(LadderDefaults.LADDER_DEFAULT_GRID_COLUMN - 1,
                                Math.max(ladderCols, maxBlockCol)));
                        sortedBlocks.removeIf(b -> b.getColumnIndex() > columnCount);
                        sortedBlocks.sort((a, b) -> {
                            int cmp = Integer.compare(a.getRowIndex(), b.getRowIndex());
                            return (cmp != 0) ? cmp : Integer.compare(a.getColumnIndex(), b.getColumnIndex());
                        });

                        float gridSize = (rectangle.getWidth() - (pageShowMinWidth * 2f) - contentsSize)
                                / Math.max(10f, columnCount + 1);
                        float gridSize2 = gridSize / 2f;
                        float gridSize3 = gridSize / 3f;
                        float gridSize4 = gridSize / 4f;
                        float gridSize6 = gridSize / 6f;
                        float gridSize12 = gridSize / 12f;

                        column = 0;
                        row = 0;
                        name = sanitizeForFont(font, jsonLadder.getName());
                        String headerText = (fileNameHeader == null) ? name : (name + " [" + fileNameHeader + "]");
                        page = pdfNewPage(doc, rectangle);
                        gridWidth = pageShowMinWidth + contentsSize;
                        gridHeight = rectangle.getHeight() - pageShowMinHeight - contentsSize;
                        contentStream = pdfPageBeginGrid(doc, page, font, fontSize, lineWidth, pageShowMinWidth,
                                pageShowMinHeight);
                        drawLadderPageHeader(contentStream, rectangle, font, fontSize, pageShowMinWidth,
                                pageShowMaxWidth, pageShowMaxHeight, fontHeight, gridWidth, gridSize, gridSize2,
                                columnCount, headerText, gridHeight);

                        int commentLadderIdx = (jsonLadder.getIdx() != null) ? jsonLadder.getIdx() : (index + 1);
                        size2 = sortedBlocks.size();
                        for (index2 = 0; index2 < size2; index2++) {
                            jsonBlock = sortedBlocks.get(index2);
                            LadderBlock blockType = LadderBlock.valueOf(jsonBlock.getBlock());
                            if (row < jsonBlock.getRowIndex()) {
                                gridWidth = pageShowMinWidth + contentsSize;
                                column = 0;
                                for (; row < jsonBlock.getRowIndex(); row++) {
                                    if (row > 0) {
                                        gridHeight -= gridSize;
                                    }
                                    if (gridHeight < (pageShowMinHeight + gridSize)) {
                                        pdfPageEndGrid(contentStream);
                                        contentStream = null;
                                        page = pdfNewPage(doc, rectangle);
                                        contentStream = pdfPageBeginGrid(doc, page, font, fontSize, lineWidth,
                                                pageShowMinWidth, pageShowMinHeight);
                                        gridHeight = rectangle.getHeight() - pageShowMinHeight - contentsSize;
                                        drawLadderPageHeader(contentStream, rectangle, font, fontSize, pageShowMinWidth,
                                                pageShowMaxWidth, pageShowMaxHeight, fontHeight, gridWidth, gridSize,
                                                gridSize2, columnCount, headerText, gridHeight);
                                    }

                                    content = String.valueOf(row + 1);
                                    float rowLabelWidth = measureTextWidth(font, fontSize, content);
                                    contentStream.beginText();
                                    contentStream.newLineAtOffset(
                                            pageShowMinWidth + ((contentsSize - rowLabelWidth) / 2f),
                                            gridHeight - gridSize2);
                                    contentStream.showText(content);
                                    contentStream.endText();
                                }
                            }
                            if (column < jsonBlock.getColumnIndex()) {
                                if (column == 0) {
                                    column = 1;
                                }
                                gridWidth += (jsonBlock.getColumnIndex() - column) * gridSize;
                                column = jsonBlock.getColumnIndex();
                            }

                            address = jsonBlock.getAddress();
                            if (address == null) {
                                comment = jsonBlock.getComment();
                                address = "";
                            } else {
                                if (address.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)) {
                                    comment = getComment(commentLadderIdx, address);
                                } else {
                                    comment = getComment(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, address);
                                }
                                address = truncateToWidth(font, fontSize, sanitizeForFont(font, address), gridSize);
                            }
                            if (comment != null) {
                                comment = sanitizeForFont(font, comment);
                                if (blockType != LadderBlock.BLOCK_COMMENT) {
                                    comment = truncateToWidth(font, fontSize, comment, gridSize);
                                }
                            }
                            if (Boolean.TRUE.equals(jsonBlock.isVertical())) {
                                contentStream.moveTo(gridWidth, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth, gridHeight);
                            }
                            if (Boolean.TRUE.equals(jsonBlock.isVerticalOr())) {
                                contentStream.moveTo(gridWidth, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth, gridHeight - gridSize);
                            }
                            contentStream.stroke();

                            switch (blockType) {
                            case BLOCK_COMMENT:
                                if (comment != null) {
                                    textWidth = gridWidth;
                                    textHeight = gridHeight;

                                    contentStream.beginText();
                                    contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize6);
                                    for (int offset = 0; offset < comment.length(); ) {
                                        int cp = comment.codePointAt(offset);
                                        int count = Character.charCount(cp);
                                        String ch = comment.substring(offset, offset + count);
                                        offset += count;
                                        float charWidth = measureTextWidth(font, fontSize, ch);
                                        textWidth += charWidth;
                                        if (textWidth > (gridWidth + gridSize - fontWidth)) {
                                            textHeight += fontHeight;
                                            if (textHeight > (gridHeight + gridSize - fontHeight)) {
                                                break;
                                            }
                                            contentStream.newLine();
                                            textWidth = gridWidth + charWidth;
                                        }
                                        contentStream.showText(ch);
                                    }
                                    contentStream.endText();
                                }
                                break;
                            case CONNECT_LINE:
                                // -
                                contentStream.moveTo(gridWidth, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize, gridHeight - gridSize2);
                                contentStream.stroke();
                                break;
                            case LOAD:
                                // address
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize6);
                                contentStream.showText(address);
                                contentStream.endText();
                                // comment
                                if (comment != null) {
                                    contentStream.beginText();
                                    contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize + gridSize6);
                                    contentStream.showText(comment);
                                    contentStream.endText();
                                }
                                // -
                                contentStream.moveTo(gridWidth, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2);
                                // -|
                                contentStream.moveTo(gridWidth + gridSize6, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2 - gridSize4);
                                // -| |
                                contentStream.moveTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 - gridSize4);
                                // -| |-
                                contentStream.moveTo(gridWidth + gridSize - gridSize6, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize, gridHeight - gridSize2);
                                contentStream.stroke();
                                break;
                            case LOAD_NOT:
                                // address
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize6);
                                contentStream.showText(address);
                                contentStream.endText();
                                // comment
                                if (comment != null) {
                                    contentStream.beginText();
                                    contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize + gridSize6);
                                    contentStream.showText(comment);
                                    contentStream.endText();
                                }
                                // -
                                contentStream.moveTo(gridWidth, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2);
                                // -|
                                contentStream.moveTo(gridWidth + gridSize6, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2 - gridSize4);
                                // -| |
                                contentStream.moveTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 - gridSize4);
                                // -| |-
                                contentStream.moveTo(gridWidth + gridSize - gridSize6, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize, gridHeight - gridSize2);
                                // -|/|-
                                contentStream.moveTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2 - gridSize4);
                                contentStream.stroke();
                                break;
                            case LOAD_RISING:
                                // address
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize6);
                                contentStream.showText(address);
                                contentStream.endText();
                                // comment
                                if (comment != null) {
                                    contentStream.beginText();
                                    contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize + gridSize6);
                                    contentStream.showText(comment);
                                    contentStream.endText();
                                }
                                // -
                                contentStream.moveTo(gridWidth, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2);
                                // -|
                                contentStream.moveTo(gridWidth + gridSize6, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2 - gridSize4);
                                // -| |
                                contentStream.moveTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 - gridSize4);
                                // -| |-
                                contentStream.moveTo(gridWidth + gridSize - gridSize6, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize, gridHeight - gridSize2);
                                // -|↑|-
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2, gridHeight - gridSize2 - gridSize4);
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2 - gridSize12,
                                        gridHeight - gridSize2 + gridSize4 - gridSize12);
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2 + gridSize12,
                                        gridHeight - gridSize2 + gridSize4 - gridSize12);
                                contentStream.stroke();
                                break;
                            case LOAD_RISING_NOT:
                                // address
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize6);
                                contentStream.showText(address);
                                contentStream.endText();
                                // comment
                                if (comment != null) {
                                    contentStream.beginText();
                                    contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize + gridSize6);
                                    contentStream.showText(comment);
                                    contentStream.endText();
                                }
                                // -
                                contentStream.moveTo(gridWidth, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2);
                                // -|
                                contentStream.moveTo(gridWidth + gridSize6, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2 - gridSize4);
                                // -| |
                                contentStream.moveTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 - gridSize4);
                                // -| |-
                                contentStream.moveTo(gridWidth + gridSize - gridSize6, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize, gridHeight - gridSize2);
                                // -|/|-
                                contentStream.moveTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2 - gridSize4);
                                // -|/↑|-
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2, gridHeight - gridSize2 - gridSize4);
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2 - gridSize12,
                                        gridHeight - gridSize2 + gridSize4 - gridSize12);
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2 + gridSize12,
                                        gridHeight - gridSize2 + gridSize4 - gridSize12);
                                contentStream.stroke();
                                break;
                            case LOAD_FALLING:
                                // address
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize6);
                                contentStream.showText(address);
                                contentStream.endText();
                                // comment
                                if (comment != null) {
                                    contentStream.beginText();
                                    contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize + gridSize6);
                                    contentStream.showText(comment);
                                    contentStream.endText();
                                }
                                // -
                                contentStream.moveTo(gridWidth, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2);
                                // -|
                                contentStream.moveTo(gridWidth + gridSize6, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2 - gridSize4);
                                // -| |
                                contentStream.moveTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 - gridSize4);
                                // -| |-
                                contentStream.moveTo(gridWidth + gridSize - gridSize6, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize, gridHeight - gridSize2);
                                // -|↓|-
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2, gridHeight - gridSize2 - gridSize4);
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 - gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2 - gridSize12,
                                        gridHeight - gridSize2 - gridSize4 + gridSize12);
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 - gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2 + gridSize12,
                                        gridHeight - gridSize2 - gridSize4 + gridSize12);
                                contentStream.stroke();
                                break;
                            case LOAD_FALLING_NOT:
                                // address
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize6);
                                contentStream.showText(address);
                                contentStream.endText();
                                // comment
                                if (comment != null) {
                                    contentStream.beginText();
                                    contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize + gridSize6);
                                    contentStream.showText(comment);
                                    contentStream.endText();
                                }
                                // -
                                contentStream.moveTo(gridWidth, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2);
                                // -|
                                contentStream.moveTo(gridWidth + gridSize6, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2 - gridSize4);
                                // -| |
                                contentStream.moveTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 - gridSize4);
                                // -| |-
                                contentStream.moveTo(gridWidth + gridSize - gridSize6, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize, gridHeight - gridSize2);
                                // -|/|-
                                contentStream.moveTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2 - gridSize4);
                                // -|/↓|-
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2, gridHeight - gridSize2 - gridSize4);
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 - gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2 - gridSize12,
                                        gridHeight - gridSize2 - gridSize4 + gridSize12);
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 - gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2 + gridSize12,
                                        gridHeight - gridSize2 - gridSize4 + gridSize12);
                                contentStream.stroke();
                                break;
                            case OUT:
                                // address
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize6);
                                contentStream.showText(address);
                                contentStream.endText();
                                // comment
                                if (comment != null) {
                                    contentStream.beginText();
                                    contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize + gridSize6);
                                    contentStream.showText(comment);
                                    contentStream.endText();
                                }
                                // -
                                contentStream.moveTo(gridWidth, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2);
                                // -(
                                contentStream.moveTo(gridWidth + gridSize3, gridHeight - gridSize2 + gridSize4);
                                contentStream.curveTo2(gridWidth, gridHeight - gridSize2, gridWidth + gridSize3,
                                        gridHeight - gridSize2 - gridSize4);
                                // -( )
                                contentStream.moveTo(gridWidth + gridSize - gridSize3,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.curveTo2(gridWidth + gridSize, gridHeight - gridSize2,
                                        gridWidth + gridSize - gridSize3, gridHeight - gridSize2 - gridSize4);
                                contentStream.stroke();
                                break;
                            case OUT_NOT:
                                // address
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize6);
                                contentStream.showText(address);
                                contentStream.endText();
                                // comment
                                if (comment != null) {
                                    contentStream.beginText();
                                    contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize + gridSize6);
                                    contentStream.showText(comment);
                                    contentStream.endText();
                                }
                                // -
                                contentStream.moveTo(gridWidth, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2);
                                // -(
                                contentStream.moveTo(gridWidth + gridSize3, gridHeight - gridSize2 + gridSize4);
                                contentStream.curveTo2(gridWidth, gridHeight - gridSize2, gridWidth + gridSize3,
                                        gridHeight - gridSize2 - gridSize4);
                                // -( )
                                contentStream.moveTo(gridWidth + gridSize - gridSize3,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.curveTo2(gridWidth + gridSize, gridHeight - gridSize2,
                                        gridWidth + gridSize - gridSize3, gridHeight - gridSize2 - gridSize4);
                                // -(/)
                                contentStream.moveTo(gridWidth + gridSize - gridSize3,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize3, gridHeight - gridSize2 - gridSize4);
                                contentStream.stroke();
                                break;
                            case OUT_RISING:
                                // address
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize6);
                                contentStream.showText(address);
                                contentStream.endText();
                                // comment
                                if (comment != null) {
                                    contentStream.beginText();
                                    contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize + gridSize6);
                                    contentStream.showText(comment);
                                    contentStream.endText();
                                }
                                // -
                                contentStream.moveTo(gridWidth, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2);
                                // -(
                                contentStream.moveTo(gridWidth + gridSize3, gridHeight - gridSize2 + gridSize4);
                                contentStream.curveTo2(gridWidth, gridHeight - gridSize2, gridWidth + gridSize3,
                                        gridHeight - gridSize2 - gridSize4);
                                // -( )
                                contentStream.moveTo(gridWidth + gridSize - gridSize3,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.curveTo2(gridWidth + gridSize, gridHeight - gridSize2,
                                        gridWidth + gridSize - gridSize3, gridHeight - gridSize2 - gridSize4);
                                // -(↑)
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2, gridHeight - gridSize2 - gridSize4);
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2 - gridSize12,
                                        gridHeight - gridSize2 + gridSize4 - gridSize12);
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2 + gridSize12,
                                        gridHeight - gridSize2 + gridSize4 - gridSize12);
                                contentStream.stroke();
                                break;
                            case OUT_RISING_NOT:
                                // address
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize6);
                                contentStream.showText(address);
                                contentStream.endText();
                                // comment
                                if (comment != null) {
                                    contentStream.beginText();
                                    contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize + gridSize6);
                                    contentStream.showText(comment);
                                    contentStream.endText();
                                }
                                // -
                                contentStream.moveTo(gridWidth, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2);
                                // -(
                                contentStream.moveTo(gridWidth + gridSize3, gridHeight - gridSize2 + gridSize4);
                                contentStream.curveTo2(gridWidth, gridHeight - gridSize2, gridWidth + gridSize3,
                                        gridHeight - gridSize2 - gridSize4);
                                // -( )
                                contentStream.moveTo(gridWidth + gridSize - gridSize3,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.curveTo2(gridWidth + gridSize, gridHeight - gridSize2,
                                        gridWidth + gridSize - gridSize3, gridHeight - gridSize2 - gridSize4);
                                // -(/)
                                contentStream.moveTo(gridWidth + gridSize - gridSize3,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize3, gridHeight - gridSize2 - gridSize4);
                                // -(/↑)
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2, gridHeight - gridSize2 - gridSize4);
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2 - gridSize12,
                                        gridHeight - gridSize2 + gridSize4 - gridSize12);
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2 + gridSize12,
                                        gridHeight - gridSize2 + gridSize4 - gridSize12);
                                contentStream.stroke();
                                break;
                            case OUT_FALLING:
                                // address
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize6);
                                contentStream.showText(address);
                                contentStream.endText();
                                // comment
                                if (comment != null) {
                                    contentStream.beginText();
                                    contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize + gridSize6);
                                    contentStream.showText(comment);
                                    contentStream.endText();
                                }
                                // -
                                contentStream.moveTo(gridWidth, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2);
                                // -(
                                contentStream.moveTo(gridWidth + gridSize3, gridHeight - gridSize2 + gridSize4);
                                contentStream.curveTo2(gridWidth, gridHeight - gridSize2, gridWidth + gridSize3,
                                        gridHeight - gridSize2 - gridSize4);
                                // -( )
                                contentStream.moveTo(gridWidth + gridSize - gridSize3,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.curveTo2(gridWidth + gridSize, gridHeight - gridSize2,
                                        gridWidth + gridSize - gridSize3, gridHeight - gridSize2 - gridSize4);
                                // -(↓)
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2, gridHeight - gridSize2 - gridSize4);
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 - gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2 - gridSize12,
                                        gridHeight - gridSize2 - gridSize4 + gridSize12);
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 - gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2 + gridSize12,
                                        gridHeight - gridSize2 - gridSize4 + gridSize12);
                                contentStream.stroke();
                                break;
                            case OUT_FALLING_NOT:
                                // address
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize6);
                                contentStream.showText(address);
                                contentStream.endText();
                                // comment
                                if (comment != null) {
                                    contentStream.beginText();
                                    contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize + gridSize6);
                                    contentStream.showText(comment);
                                    contentStream.endText();
                                }
                                // -
                                contentStream.moveTo(gridWidth, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2);
                                // -(
                                contentStream.moveTo(gridWidth + gridSize3, gridHeight - gridSize2 + gridSize4);
                                contentStream.curveTo2(gridWidth, gridHeight - gridSize2, gridWidth + gridSize3,
                                        gridHeight - gridSize2 - gridSize4);
                                // -( )
                                contentStream.moveTo(gridWidth + gridSize - gridSize3,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.curveTo2(gridWidth + gridSize, gridHeight - gridSize2,
                                        gridWidth + gridSize - gridSize3, gridHeight - gridSize2 - gridSize4);
                                // -(/)
                                contentStream.moveTo(gridWidth + gridSize - gridSize3,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize3, gridHeight - gridSize2 - gridSize4);
                                // -(/↓)
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2, gridHeight - gridSize2 - gridSize4);
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 - gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2 - gridSize12,
                                        gridHeight - gridSize2 - gridSize4 + gridSize12);
                                contentStream.moveTo(gridWidth + gridSize2, gridHeight - gridSize2 - gridSize4);
                                contentStream.lineTo(gridWidth + gridSize2 + gridSize12,
                                        gridHeight - gridSize2 - gridSize4 + gridSize12);
                                contentStream.stroke();
                                break;
                            case COMPARISON_EQUAL:
                            case COMPARISON_NOT_EQUAL:
                            case COMPARISON_LESS:
                            case COMPARISON_LESS_EQUAL:
                            case COMPARISON_GREATER:
                            case COMPARISON_GREATER_EQUAL:
                            case COMPARISON_AND_BITS:
                            case COMPARISON_OR_BITS:
                            case COMPARISON_XOR_BITS:
                                // address
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize6);
                                contentStream.showText(address);
                                contentStream.endText();
                                // comment
                                if (comment != null) {
                                    contentStream.beginText();
                                    contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize + gridSize6);
                                    contentStream.showText(comment);
                                    contentStream.endText();
                                }
                                // address
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth + gridSize6, gridHeight - gridSize2);
                                contentStream.showText(formatBlockFunction(font, fontSize, gridSize - gridSize6,
                                        jsonBlock, 0));
                                contentStream.endText();
                                // -
                                contentStream.moveTo(gridWidth, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2);
                                // -|
                                contentStream.moveTo(gridWidth + gridSize6, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2 - gridSize4);
                                // -| |
                                contentStream.moveTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 - gridSize4);
                                // -| |-
                                contentStream.moveTo(gridWidth + gridSize - gridSize6, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize, gridHeight - gridSize2);
                                contentStream.stroke();
                                // command
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth + gridSize6,
                                        gridHeight - gridSize2 + gridSize6);
                                contentStream.showText(blockType.toCommand());
                                contentStream.endText();
                                break;
                            case SET:
                            case RESET:
                            case ALTERNATE:
                            case INCREMENT:
                            case DECREMENT:
                            case RANDOM:
                                // address
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize6);
                                contentStream.showText(address);
                                contentStream.endText();
                                // comment
                                if (comment != null) {
                                    contentStream.beginText();
                                    contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize + gridSize6);
                                    contentStream.showText(comment);
                                    contentStream.endText();
                                }
                                // -
                                contentStream.moveTo(gridWidth, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2);
                                // -|
                                contentStream.moveTo(gridWidth + gridSize6, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2 - gridSize4);
                                // -| |
                                contentStream.moveTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 - gridSize4);
                                contentStream.stroke();
                                // command
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth + gridSize6,
                                        gridHeight - gridSize2 + gridSize6);
                                contentStream.showText(blockType.toCommand());
                                contentStream.endText();
                                break;
                            case NOT_BITS:
                            case ABSOLUTE:
                            case TIMER:
                            case TIMER_OFF:
                            case TIMER_RETENTIVE:
                            case COUNTER:
                            case MOVE:
                                // address
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize6);
                                contentStream.showText(address);
                                contentStream.endText();
                                // comment
                                if (comment != null) {
                                    contentStream.beginText();
                                    contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize + gridSize6);
                                    contentStream.showText(comment);
                                    contentStream.endText();
                                }
                                // address
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth + gridSize6, gridHeight - gridSize2);
                                contentStream.showText(formatBlockFunction(font, fontSize, gridSize - gridSize6,
                                        jsonBlock, 0));
                                contentStream.endText();
                                // -
                                contentStream.moveTo(gridWidth, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2);
                                // -|
                                contentStream.moveTo(gridWidth + gridSize6, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2 - gridSize4);
                                // -| |
                                contentStream.moveTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 - gridSize4);
                                contentStream.stroke();
                                // command
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth + gridSize6,
                                        gridHeight - gridSize2 + gridSize6);
                                contentStream.showText(LadderBlock.valueOf(jsonBlock.getBlock()).toCommand());
                                contentStream.endText();
                                break;
                            case TIMER_NOT:
                            case COUNTER_NOT:
                                // address
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize6);
                                contentStream.showText(address);
                                contentStream.endText();
                                // comment
                                if (comment != null) {
                                    contentStream.beginText();
                                    contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize + gridSize6);
                                    contentStream.showText(comment);
                                    contentStream.endText();
                                }
                                // address
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth + gridSize6, gridHeight - gridSize2);
                                contentStream.showText(formatBlockFunction(font, fontSize, gridSize - gridSize6,
                                        jsonBlock, 0));
                                contentStream.endText();
                                // -
                                contentStream.moveTo(gridWidth, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2);
                                // -|
                                contentStream.moveTo(gridWidth + gridSize6, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2 - gridSize4);
                                // /
                                contentStream.moveTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2 - gridSize4);
                                // -| |
                                contentStream.moveTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 - gridSize4);
                                contentStream.stroke();
                                // command
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth + gridSize6,
                                        gridHeight - gridSize2 + gridSize6);
                                contentStream.showText(blockType.toCommand());
                                contentStream.endText();
                                break;
                            case AND_BITS:
                            case OR_BITS:
                            case XOR_BITS:
                            case ADDITION:
                            case SUBTRACTION:
                            case MULTIPLICATION:
                            case DIVISION:
                            case MODULO:
                            case MINIMUM:
                            case MAXIMUM:
                            case AVERAGE:
                            case SHIFT_LEFT_BITS:
                            case SHIFT_RIGHT_BITS:
                            case SIGMOID:
                                // address
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize6);
                                contentStream.showText(address);
                                contentStream.endText();
                                // comment
                                if (comment != null) {
                                    contentStream.beginText();
                                    contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize + gridSize6);
                                    contentStream.showText(comment);
                                    contentStream.endText();
                                }
                                // address
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth + gridSize6, gridHeight - gridSize2);
                                contentStream.showText(formatBlockFunction(font, fontSize, gridSize - gridSize6,
                                        jsonBlock, 0));
                                contentStream.endText();
                                // address
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth + gridSize6,
                                        gridHeight - gridSize2 - gridSize6);
                                contentStream.showText(formatBlockFunction(font, fontSize, gridSize - gridSize6,
                                        jsonBlock, 1));
                                contentStream.endText();
                                // -
                                contentStream.moveTo(gridWidth, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2);
                                // -|
                                contentStream.moveTo(gridWidth + gridSize6, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2 - gridSize4);
                                // -| |
                                contentStream.moveTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 - gridSize4);
                                contentStream.stroke();
                                // command
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth + gridSize6,
                                        gridHeight - gridSize2 + gridSize6);
                                contentStream.showText(blockType.toCommand());
                                contentStream.endText();
                                break;
                            case SCRIPT:
                                // address
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize6);
                                contentStream.showText(address);
                                contentStream.endText();
                                // comment
                                if (comment != null) {
                                    contentStream.beginText();
                                    contentStream.newLineAtOffset(gridWidth, gridHeight - gridSize + gridSize6);
                                    contentStream.showText(comment);
                                    contentStream.endText();
                                }
                                // script
                                if (jsonBlock.getBlockScript() != null) {
                                    String fittedScript = truncateToWidth(font, fontSize,
                                            sanitizeForFont(font, jsonBlock.getBlockScript()),
                                            gridSize - gridSize6);
                                    contentStream.beginText();
                                    contentStream.newLineAtOffset(gridWidth + gridSize6, gridHeight - gridSize2);
                                    contentStream.showText(fittedScript);
                                    contentStream.endText();
                                }
                                // -
                                contentStream.moveTo(gridWidth, gridHeight - gridSize2);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2);
                                // -|
                                contentStream.moveTo(gridWidth + gridSize6, gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize6, gridHeight - gridSize2 - gridSize4);
                                // -| |
                                contentStream.moveTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 + gridSize4);
                                contentStream.lineTo(gridWidth + gridSize - gridSize6,
                                        gridHeight - gridSize2 - gridSize4);
                                contentStream.stroke();
                                // command
                                contentStream.beginText();
                                contentStream.newLineAtOffset(gridWidth + gridSize6,
                                        gridHeight - gridSize2 + gridSize6);
                                contentStream.showText(blockType.toCommand());
                                contentStream.endText();
                                break;
                            default:
                                break;
                        }
                    }
                    pdfPageEndGrid(contentStream);
                    contentStream = null;
                }

                if (options_.includeIoTable()) {
                    drawIoAppendixPages(doc, rectangle, font, fontSize, pageShowMinWidth, pageShowMaxWidth,
                            pageShowMinHeight, pageShowMaxHeight, fontHeight, lineWidth, fileNameHeader);
                }

                // page footer timestamp and count
                String exportedAt = sanitizeForFont(font, FOOTER_TIMESTAMP_FORMAT.format(LocalDateTime.now()));
                for (index = 0; index < doc.getNumberOfPages(); index++) {
                    line = (index + 1) + " / " + doc.getNumberOfPages();
                    float footerWidth = measureTextWidth(font, fontSize, line);
                    contentStream = pdfPageBeginGrid(doc, doc.getPage(index), font, fontSize, lineWidth,
                            pageShowMinWidth, pageShowMinHeight);
                    contentStream.beginText();
                    contentStream.newLineAtOffset(pageShowMinWidth, pageShowMinHeight);
                    contentStream.showText(exportedAt);
                    contentStream.endText();
                    contentStream.beginText();
                    contentStream.newLineAtOffset((rectangle.getWidth() - footerWidth) / 2f, pageShowMinHeight);
                    contentStream.showText(line);
                    contentStream.endText();
                    pdfPageEndGrid(contentStream);
                    contentStream = null;
                }

                Path target = file.toAbsolutePath().normalize();
                Path parent = target.getParent();
                if ((parent == null) || !Files.isDirectory(parent)) {
                    return null;
                }
                Path tmp = null;
                try {
                    tmp = Files.createTempFile(parent, ".ladder-", ".pdf.tmp");
                    doc.save(tmp.toFile());
                    try {
                        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING,
                                StandardCopyOption.ATOMIC_MOVE);
                    } catch (AtomicMoveNotSupportedException ex) {
                        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                    tmp = null;
                    return file;
                } finally {
                    if (tmp != null) {
                        try {
                            Files.deleteIfExists(tmp);
                        } catch (IOException ignored) {
                        }
                    }
                }
                } finally {
                    if (contentStream != null) {
                        try {
                            pdfPageEndGrid(contentStream);
                        } catch (IOException ex) {
                            Console.writeStackTrace(LadderPdfExporter.class.getName(), ex);
                        }
                    }
                }
            } catch (IOException ex) {
                Console.writeStackTrace(LadderPdfExporter.class.getName(), ex);
            }
        }
        return null;
    }

    private record IoAppendixRow(String scope, String address, String comment, String value) {
    }

    private void drawIoAppendixPages(PDDocument doc, PDRectangle rectangle, PDFont font, float fontSize,
            float minX, float maxX, float minY, float maxY, float fontHeight, float lineWidth,
            String fileNameHeader) throws IOException {
        Map<Integer, String> scopeNames = new LinkedHashMap<>();
        scopeNames.put(LadderDefaults.LADDER_GLOBAL_ADDRESS_INDEX, I18n.get("ladder.io.global"));
        if (ladderJson_.getLadders() != null) {
            for (LadderJsonLadder jl : ladderJson_.getLadders()) {
                if ((jl != null) && (jl.getIdx() != null)) {
                    String n = (jl.getName() != null) ? jl.getName() : ("#" + jl.getIdx());
                    scopeNames.put(jl.getIdx(), n);
                }
            }
        }

        Map<String, IoAppendixRow> rowMap = new LinkedHashMap<>();
        if (ladderJson_.getComments() != null) {
            for (LadderJsonComment jc : ladderJson_.getComments()) {
                if ((jc == null) || (jc.address() == null)) {
                    continue;
                }
                int idx = (jc.idx() != null) ? jc.idx() : 0;
                String scope = scopeNames.getOrDefault(idx, "#" + idx);
                String cmt = (jc.comment() != null) ? jc.comment() : "";
                String val = (jc.value() != null)
                        ? LadderNumber.formatDisplay(jc.value(), LadderNumber.RADIX_DECIMAL)
                        : "";
                rowMap.put(idx + ":" + jc.address(), new IoAppendixRow(scope, jc.address(), cmt, val));
            }
        }
        if (commentMap_ != null) {
            for (int idx = 0; idx < commentMap_.size(); idx++) {
                ConcurrentHashMap<String, String> cm = commentMap_.get(idx);
                if (cm == null) {
                    continue;
                }
                String scope = scopeNames.getOrDefault(idx, "#" + idx);
                for (Map.Entry<String, String> entry : cm.entrySet()) {
                    if (entry.getKey() != null) {
                        rowMap.putIfAbsent(idx + ":" + entry.getKey(),
                                new IoAppendixRow(scope, entry.getKey(),
                                        (entry.getValue() != null) ? entry.getValue() : "", ""));
                    }
                }
            }
        }

        List<IoAppendixRow> rows = new ArrayList<>(rowMap.values());
        float availW = maxX - minX;
        float colScope = minX;
        float wScope = availW * 0.18f;
        float colAddr = minX + wScope;
        float wAddr = availW * 0.24f;
        float colComment = colAddr + wAddr;
        float wComment = availW * 0.40f;
        float colVal = colComment + wComment;
        float wVal = availW * 0.18f;
        float rowStep = Math.max(fontHeight * 1.6f, 12f);

        String titleBase = sanitizeForFont(font, I18n.get("ladder.pdf.ioTable.title"));
        String title = (fileNameHeader == null) ? titleBase : (titleBase + " [" + fileNameHeader + "]");

        int rowIdx = 0;
        boolean drewEmpty = false;
        while ((rowIdx < rows.size()) || (!drewEmpty && rows.isEmpty())) {
            PDPage page = pdfNewPage(doc, rectangle);
            PDPageContentStream cs = pdfPageBeginGrid(doc, page, font, fontSize, lineWidth, minY, minX);
            try {
                String fittedTitle = truncateToWidth(font, fontSize, title, availW);
                float titleW = measureTextWidth(font, fontSize, fittedTitle);
                cs.beginText();
                cs.newLineAtOffset((rectangle.getWidth() - titleW) / 2f, maxY - fontHeight);
                cs.showText(fittedTitle);
                cs.endText();

                float y = maxY - (fontHeight * 3f);
                drawIoTableLine(cs, font, fontSize,
                        colScope, wScope, I18n.get("ladder.col.name"),
                        colAddr, wAddr, I18n.get("ladder.col.address"),
                        colComment, wComment, I18n.get("ladder.col.comment"),
                        colVal, wVal, I18n.get("ladder.col.value"),
                        y);
                y -= (fontHeight * 0.5f);
                cs.setLineWidth(0.5f);
                cs.moveTo(minX, y);
                cs.lineTo(maxX, y);
                cs.stroke();
                cs.setLineWidth(lineWidth);
                y -= rowStep;

                if (rows.isEmpty()) {
                    String emptyMsg = truncateToWidth(font, fontSize,
                            sanitizeForFont(font, I18n.get("ladder.pdf.ioTable.empty")), availW);
                    cs.beginText();
                    cs.newLineAtOffset(minX, y);
                    cs.showText(emptyMsg);
                    cs.endText();
                    drewEmpty = true;
                } else {
                    while ((rowIdx < rows.size()) && (y >= (minY + rowStep * 1.5f))) {
                        IoAppendixRow r = rows.get(rowIdx++);
                        drawIoTableLine(cs, font, fontSize,
                                colScope, wScope, r.scope(),
                                colAddr, wAddr, r.address(),
                                colComment, wComment, r.comment(),
                                colVal, wVal, r.value(),
                                y);
                        y -= rowStep;
                    }
                }
            } finally {
                pdfPageEndGrid(cs);
            }
        }
    }

    private static void drawIoTableLine(PDPageContentStream cs, PDFont font, float fontSize,
            float x1, float w1, String s1,
            float x2, float w2, String s2,
            float x3, float w3, String s3,
            float x4, float w4, String s4,
            float y) throws IOException {
        float pad = 4f;
        drawTableCell(cs, font, fontSize, x1, y, Math.max(10f, w1 - pad), s1);
        drawTableCell(cs, font, fontSize, x2, y, Math.max(10f, w2 - pad), s2);
        drawTableCell(cs, font, fontSize, x3, y, Math.max(10f, w3 - pad), s3);
        drawTableCell(cs, font, fontSize, x4, y, Math.max(10f, w4 - pad), s4);
    }

    private static void drawTableCell(PDPageContentStream cs, PDFont font, float fontSize,
            float x, float y, float maxWidth, String raw) throws IOException {
        String text = truncateToWidth(font, fontSize, sanitizeForFont(font, raw), maxWidth);
        if (!text.isEmpty()) {
            cs.beginText();
            cs.newLineAtOffset(x, y);
            cs.showText(text);
            cs.endText();
        }
    }
}
