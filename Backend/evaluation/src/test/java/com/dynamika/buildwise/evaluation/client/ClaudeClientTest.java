package com.dynamika.buildwise.evaluation.client;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dynamika.buildwise.evaluation.exception.UpstreamException;
import org.junit.jupiter.api.Test;

class ClaudeClientTest {
    @Test
    void withoutKeyItSaysWhatIsMissing() {
        ClaudeClient client = new ClaudeClient(" ", "modele", "http://localhost:1");
        assertThatThrownBy(client::requireKey).isInstanceOf(UpstreamException.class)
                .hasMessageContaining("ANTHROPIC_API_KEY");
    }
}
