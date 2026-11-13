package com.anupam.claimsai.document;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Optional;

import com.anupam.claimsai.config.DocumentProperties;
import net.sourceforge.tess4j.Tesseract;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class Tess4JOcrService implements OcrService {

    private static final Logger log = LoggerFactory.getLogger(Tess4JOcrService.class);

    private final DocumentProperties props;

    public Tess4JOcrService(DocumentProperties props) {
        this.props = props;
    }

    @Override
    public Optional<String> recognize(PDDocument pdf) {
        if (!props.ocrConfigured()) {
            log.info("OCR skipped: claims.document.tessdata-path is not configured");
            return Optional.empty();
        }
        try {
            Tesseract tesseract = new Tesseract();
            tesseract.setDatapath(props.tessdataPath());
            tesseract.setLanguage(props.ocrLanguage());
            PDFRenderer renderer = new PDFRenderer(pdf);
            int pages = Math.min(pdf.getNumberOfPages(), props.ocrMaxPages());
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < pages; i++) {
                BufferedImage page = renderer.renderImageWithDPI(i, props.ocrDpi());
                text.append(tesseract.doOCR(page)).append('\n');
            }
            return Optional.of(text.toString());
        } catch (IOException | net.sourceforge.tess4j.TesseractException | LinkageError e) {
            log.warn("OCR failed: {}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }
}
