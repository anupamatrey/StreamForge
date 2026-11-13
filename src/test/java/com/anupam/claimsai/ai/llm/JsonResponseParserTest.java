package com.anupam.claimsai.ai.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.anupam.claimsai.entity.ShotType;
import org.junit.jupiter.api.Test;

class JsonResponseParserTest {

    record Shot(ShotType shotType, Double confidence) {
    }

    @Test
    void parsesPlainJson() {
        Shot s = JsonResponseParser.parse("{\"shot_type\":\"FRONT\",\"confidence\":0.9}", Shot.class);
        assertThat(s.shotType()).isEqualTo(ShotType.FRONT);
        assertThat(s.confidence()).isEqualTo(0.9);
    }

    @Test
    void toleratesMarkdownFencesProseAndEnumCase() {
        String raw = "Sure! Here you go:\n```json\n{\"shot_type\":\"front_left\",\"confidence\":0.7,\"extra\":1}\n```\nDone.";
        Shot s = JsonResponseParser.parse(raw, Shot.class);
        assertThat(s.shotType()).isEqualTo(ShotType.FRONT_LEFT);
    }

    @Test
    void rejectsUnknownEnumValue() {
        assertThatThrownBy(() -> JsonResponseParser.parse("{\"shot_type\":\"UNDERCARRIAGE\"}", Shot.class))
                .isInstanceOf(InvalidAiResponseException.class);
    }

    @Test
    void rejectsReplyWithoutJson() {
        assertThatThrownBy(() -> JsonResponseParser.parse("I cannot help with that", Shot.class))
                .isInstanceOf(InvalidAiResponseException.class);
        assertThatThrownBy(() -> JsonResponseParser.parse(null, Shot.class))
                .isInstanceOf(InvalidAiResponseException.class);
    }

    @Test
    void rejectsTruncatedJson() {
        assertThatThrownBy(() -> JsonResponseParser.parse("{\"shot_type\":\"FRONT\",\"confid}", Shot.class))
                .isInstanceOf(InvalidAiResponseException.class);
    }
}
