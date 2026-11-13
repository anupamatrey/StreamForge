package com.anupam.claimsai.document;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import com.anupam.claimsai.config.DocumentProperties;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.tika.Tika;
import org.apache.tika.exception.TikaException;
import org.springframework.stereotype.Component;

/** PDFBox for PDF, POI for docx, Tika for everything else (legacy doc, plain text). OCR only without a text layer. */
@Component
public class DocumentTextExtractor {

    private static final String PDF = "application/pdf";
    private static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    private final OcrService ocr;
    private final DocumentProperties props;
    private final Tika tika = new Tika();

    public DocumentTextExtractor(OcrService ocr, DocumentProperties props) {
        this.ocr = ocr;
        this.props = props;
    }

    public ExtractedText extract(byte[] content, String mimeType) throws IOException {
        if (PDF.equals(mimeType)) {
            return fromPdf(content);
        }
        if (DOCX.equals(mimeType)) {
            try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(content));
                 XWPFWordExtractor extractor = new XWPFWordExtractor(doc)) {
                return new ExtractedText(extractor.getText(), null, false);
            }
        }
        if (mimeType != null && mimeType.startsWith("text/")) {
            return new ExtractedText(new String(content, StandardCharsets.UTF_8), null, false);
        }
        try {
            return new ExtractedText(tika.parseToString(new ByteArrayInputStream(content)), null, false);
        } catch (TikaException e) {
            throw new IOException("Could not parse document", e);
        }
    }

    private ExtractedText fromPdf(byte[] content) throws IOException {
        try (PDDocument pdf = Loader.loadPDF(content)) {
            int pages = pdf.getNumberOfPages();
            String text = new PDFTextStripper().getText(pdf);
            if (text.strip().length() >= props.minTextLength()) {
                return new ExtractedText(text, pages, false);
            }
            return ocr.recognize(pdf)
                    .map(ocrText -> new ExtractedText(ocrText, pages, true))
                    .orElse(new ExtractedText(text, pages, false));
        }
    }
}
