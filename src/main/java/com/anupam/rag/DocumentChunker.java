package com.anupam.rag;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.hwpf.extractor.WordExtractor;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public final class DocumentChunker {
    private static final int MAX_OVERLAP_CHARS = 200;
    private static final int MIN_PAGES_FOR_REPEATED_LINES = 3;
    private static final int MAX_REPEATED_LINE_CHARS = 100;
    private static final int MAX_HEADING_CHARS = 80;
    private static final Pattern PAGE_NUMBER_LINE =
            Pattern.compile("(?i)(page\\s*\\d+(\\s*(of|/)\\s*\\d+)?|\\d+\\s*(of|/)\\s*\\d+)");
    private static final Pattern BULLET_LINE =
            Pattern.compile("(?:[-*\\u2022\\u00B7\\u25AA\\u25E6]|\\(?[0-9A-Za-z]{1,3}[.)])\\s.*");
    private static final Pattern SENTENCE_END = Pattern.compile("(?<=[.!?;])\\s+");

    private DocumentChunker() {
    }

    /** A page of extracted text; {@code number} is null when the format has no pages (DOC/DOCX). */
    public record Page(Integer number, String text) {
    }

    /** A chunk of text. It never spans two pages; {@code page} is null when unknown. */
    public record Chunk(int index, Integer page, String text) {
    }

    /** A sentence or paragraph-level unit; {@code startsUnit} is true for the first piece of a heading, bullet or paragraph. */
    private record Piece(String text, boolean startsUnit) {
    }

    /** Extracts text per page from a .pdf, or as a single page-less text for .docx and .doc, chosen by file extension. */
    public static List<Page> extractPages(String filename, byte[] content) throws IOException {
        String name = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        if (name.endsWith(".pdf")) {
            try (PDDocument document = Loader.loadPDF(content)) {
                PDFTextStripper stripper = new PDFTextStripper();
                List<Page> pages = new ArrayList<>(document.getNumberOfPages());
                for (int number = 1; number <= document.getNumberOfPages(); number++) {
                    stripper.setStartPage(number);
                    stripper.setEndPage(number);
                    pages.add(new Page(number, stripper.getText(document)));
                }
                return pages;
            }
        }
        if (name.endsWith(".docx")) {
            try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(content));
                 XWPFWordExtractor extractor = new XWPFWordExtractor(document)) {
                return List.of(new Page(null, extractor.getText()));
            }
        }
        if (name.endsWith(".doc")) {
            try (WordExtractor extractor = new WordExtractor(new ByteArrayInputStream(content))) {
                return List.of(new Page(null, extractor.getText()));
            }
        }
        throw new IllegalArgumentException("Unsupported file type; use .pdf, .docx or .doc");
    }

    /**
     * Splits pages into chunks of at most chunkSize characters, breaking at sentence and paragraph boundaries.
     * Consecutive chunks on a page share up to 20% of chunkSize (at most 200 characters). Sentences longer than
     * chunkSize are split at word boundaries. Lines repeated on at least half of the pages (headers, footers)
     * and standalone page-number lines are removed.
     */
    public static List<Chunk> chunk(List<Page> pages, int chunkSize) {
        if (chunkSize <= 0) {
            throw new IllegalArgumentException("chunkSize must be positive");
        }
        Set<String> repeated = repeatedLines(pages);
        List<Chunk> chunks = new ArrayList<>();
        for (Page page : pages) {
            for (String text : pack(pieces(page.text(), repeated, chunkSize), chunkSize)) {
                chunks.add(new Chunk(chunks.size(), page.number(), text));
            }
        }
        return chunks;
    }

    private static Set<String> repeatedLines(List<Page> pages) {
        if (pages.size() < MIN_PAGES_FOR_REPEATED_LINES) {
            return Set.of();
        }
        Map<String, Integer> pageCounts = new HashMap<>();
        for (Page page : pages) {
            Set<String> seen = new HashSet<>();
            for (String raw : page.text().split("\\R")) {
                String line = normalize(raw);
                if (!line.isEmpty() && line.length() <= MAX_REPEATED_LINE_CHARS && seen.add(line)) {
                    pageCounts.merge(line, 1, Integer::sum);
                }
            }
        }
        int threshold = (int) Math.ceil(pages.size() / 2.0);
        Set<String> repeated = new HashSet<>();
        pageCounts.forEach((line, count) -> {
            if (count >= threshold) {
                repeated.add(line);
            }
        });
        return repeated;
    }

    private static List<Piece> pieces(String text, Set<String> repeated, int chunkSize) {
        List<Piece> pieces = new ArrayList<>();
        StringBuilder paragraph = new StringBuilder();
        for (String raw : (text == null ? "" : text).split("\\R")) {
            String line = normalize(raw);
            if (line.isEmpty()) {
                addUnit(pieces, paragraph.toString(), chunkSize);
                paragraph.setLength(0);
                continue;
            }
            if (repeated.contains(line) || PAGE_NUMBER_LINE.matcher(line).matches()) {
                continue;
            }
            if (isHeading(line)) {
                addUnit(pieces, paragraph.toString(), chunkSize);
                paragraph.setLength(0);
                addUnit(pieces, line, chunkSize);
            } else if (BULLET_LINE.matcher(line).matches()) {
                addUnit(pieces, paragraph.toString(), chunkSize);
                paragraph.setLength(0);
                paragraph.append(line);
            } else {
                if (!paragraph.isEmpty()) {
                    paragraph.append(' ');
                }
                paragraph.append(line);
            }
        }
        addUnit(pieces, paragraph.toString(), chunkSize);
        return pieces;
    }

    private static boolean isHeading(String line) {
        char first = line.charAt(0);
        return line.length() <= MAX_HEADING_CHARS
                && (Character.isUpperCase(first) || Character.isDigit(first))
                && !line.matches(".*[.;,:]$");
    }

    private static void addUnit(List<Piece> pieces, String unit, int chunkSize) {
        if (unit.isEmpty()) {
            return;
        }
        boolean startsUnit = true;
        for (String sentence : SENTENCE_END.split(unit)) {
            for (String part : hardSplit(sentence, chunkSize)) {
                pieces.add(new Piece(part, startsUnit));
                startsUnit = false;
            }
        }
    }

    private static List<String> hardSplit(String text, int max) {
        if (text.length() <= max) {
            return List.of(text);
        }
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String word : text.split(" ")) {
            while (word.length() > max) {
                if (!current.isEmpty()) {
                    parts.add(current.toString());
                    current.setLength(0);
                }
                parts.add(word.substring(0, max));
                word = word.substring(max);
            }
            if (current.isEmpty()) {
                current.append(word);
            } else if (current.length() + 1 + word.length() <= max) {
                current.append(' ').append(word);
            } else {
                parts.add(current.toString());
                current.setLength(0);
                current.append(word);
            }
        }
        if (!current.isEmpty()) {
            parts.add(current.toString());
        }
        return parts;
    }

    private static List<String> pack(List<Piece> pieces, int chunkSize) {
        int overlap = Math.min(chunkSize / 5, MAX_OVERLAP_CHARS);
        List<String> chunks = new ArrayList<>();
        List<Piece> buffer = List.of();
        for (Piece piece : pieces) {
            if (!buffer.isEmpty() && render(append(buffer, piece)).length() > chunkSize) {
                chunks.add(render(buffer));
                buffer = overlapTail(buffer, overlap);
                if (!buffer.isEmpty() && render(append(buffer, piece)).length() > chunkSize) {
                    buffer = List.of();
                }
            }
            buffer = append(buffer, piece);
        }
        if (!buffer.isEmpty()) {
            chunks.add(render(buffer));
        }
        return chunks;
    }

    private static List<Piece> overlapTail(List<Piece> buffer, int overlap) {
        List<Piece> tail = List.of();
        for (int i = buffer.size() - 1; i >= 0; i--) {
            List<Piece> candidate = new ArrayList<>(tail);
            candidate.add(0, buffer.get(i));
            if (render(candidate).length() > overlap) {
                break;
            }
            tail = candidate;
        }
        return tail;
    }

    private static List<Piece> append(List<Piece> pieces, Piece piece) {
        List<Piece> result = new ArrayList<>(pieces);
        result.add(piece);
        return result;
    }

    private static String render(List<Piece> pieces) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < pieces.size(); i++) {
            Piece piece = pieces.get(i);
            if (i > 0) {
                text.append(piece.startsUnit() ? '\n' : ' ');
            }
            text.append(piece.text());
        }
        return text.toString();
    }

    private static String normalize(String line) {
        return line.strip().replaceAll("\\s+", " ");
    }
}
