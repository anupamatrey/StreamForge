package com.anupam.claimsai.document;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import com.anupam.claimsai.config.DocumentProperties;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;

class DocumentTextExtractorTest {

    private static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    private final DocumentProperties props = new DocumentProperties(null, null, 0, 0, 0, 0);
    private final DocumentTextExtractor extractor = new DocumentTextExtractor(pdf -> Optional.empty(), props);

    @Test
    void readsPlainText() throws Exception {
        ExtractedText t = extractor.extract("Report Number: 1".getBytes(StandardCharsets.UTF_8), "text/plain");
        assertThat(t.text()).contains("Report Number: 1");
        assertThat(t.ocrUsed()).isFalse();
    }

    @Test
    void readsDocx() throws Exception {
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.createParagraph().createRun().setText("Police Report for claim");
            doc.write(out);
            assertThat(extractor.extract(out.toByteArray(), DOCX).text()).contains("Police Report");
        }
    }

    @Test
    void readsPdfTextLayerWithoutOcr() throws Exception {
        ExtractedText t = extractor.extract(pdf("Repair Estimate total amount 1200 dollars"), "application/pdf");
        assertThat(t.text()).contains("Repair Estimate");
        assertThat(t.pageCount()).isEqualTo(1);
        assertThat(t.ocrUsed()).isFalse();
    }

    @Test
    void usesOcrOnlyWhenPdfHasNoTextLayer() throws Exception {
        DocumentTextExtractor withOcr = new DocumentTextExtractor(pdf -> Optional.of("scanned text"), props);
        ExtractedText scanned = withOcr.extract(pdf(null), "application/pdf");
        assertThat(scanned.ocrUsed()).isTrue();
        assertThat(scanned.text()).isEqualTo("scanned text");

        ExtractedText noOcr = extractor.extract(pdf(null), "application/pdf");
        assertThat(noOcr.isBlank()).isTrue();
        assertThat(noOcr.ocrUsed()).isFalse();
    }

    private static byte[] pdf(String text) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            if (text != null) {
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    cs.beginText();
                    cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    cs.newLineAtOffset(50, 700);
                    cs.showText(text);
                    cs.endText();
                }
            }
            doc.save(out);
            return out.toByteArray();
        }
    }
}
