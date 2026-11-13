package com.anupam.claimsai.document;

import java.util.Optional;

import org.apache.pdfbox.pdmodel.PDDocument;

/** OCR fallback for scanned PDFs. Implementations must return empty when OCR is unavailable. */
public interface OcrService {

    Optional<String> recognize(PDDocument pdf);
}
