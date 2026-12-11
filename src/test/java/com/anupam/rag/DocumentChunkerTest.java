package com.anupam.rag;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class DocumentChunkerTest {

    @Test
    void chunksNeverSpanPagesAndKeepPageNumbers() {
        List<DocumentChunker.Page> pages = List.of(
                new DocumentChunker.Page(1, "Coverage A applies to the insured dwelling. Limits are listed here."),
                new DocumentChunker.Page(2, "Exclusion B removes flood damage from coverage."));

        List<DocumentChunker.Chunk> chunks = DocumentChunker.chunk(pages, 500);

        assertThat(chunks).isNotEmpty();
        assertThat(chunks).allSatisfy(c -> assertThat(c.page()).isIn(1, 2));
        assertThat(chunks.stream().filter(c -> c.page() == 1).map(DocumentChunker.Chunk::text))
                .allSatisfy(t -> assertThat(t).doesNotContain("Exclusion"));
        assertThat(chunks.stream().filter(c -> c.page() == 2).map(DocumentChunker.Chunk::text))
                .allSatisfy(t -> assertThat(t).doesNotContain("Coverage A"));
    }

    @Test
    void documentsWithoutPagesHaveNullPage() {
        List<DocumentChunker.Page> pages = List.of(new DocumentChunker.Page(null, "Plain word document text."));

        List<DocumentChunker.Chunk> chunks = DocumentChunker.chunk(pages, 500);

        assertThat(chunks).isNotEmpty();
        assertThat(chunks).allSatisfy(c -> assertThat(c.page()).isNull());
    }

    @Test
    void repeatedHeadersAreRemovedAcrossPages() {
        String header = "AAA Auto Policy Declarations";
        List<DocumentChunker.Page> pages = List.of(
                new DocumentChunker.Page(1, header + "\nMedical payments coverage pays expenses."),
                new DocumentChunker.Page(2, header + "\nUninsured motorist coverage pays damages."),
                new DocumentChunker.Page(3, header + "\nRoadside assistance is optional."));

        List<DocumentChunker.Chunk> chunks = DocumentChunker.chunk(pages, 500);

        assertThat(chunks).allSatisfy(c -> assertThat(c.text()).doesNotContain(header));
    }

    @Test
    void chunksStayWithinChunkSize() {
        String sentence = "This clause describes a coverage limit in plain language. ";
        List<DocumentChunker.Page> pages = List.of(new DocumentChunker.Page(1, sentence.repeat(60)));

        List<DocumentChunker.Chunk> chunks = DocumentChunker.chunk(pages, 300);

        assertThat(chunks.size()).isGreaterThan(1);
        assertThat(chunks).allSatisfy(c -> assertThat(c.text().length()).isLessThanOrEqualTo(300));
    }
}
