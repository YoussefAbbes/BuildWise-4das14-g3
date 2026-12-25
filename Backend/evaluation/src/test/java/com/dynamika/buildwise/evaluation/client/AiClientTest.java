package com.dynamika.buildwise.evaluation.client;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AiClientTest {
    @Test
    void onlyTheErrorCodeIsLogged() {
        assertThat(AiClient.errorCode("""
                {"error":{"message":"Ali sans casque","type":"invalid_request_error","code":"json_validate_failed",
                 "failed_generation":"Ali sans casque"}}""")).isEqualTo("json_validate_failed");
        assertThat(AiClient.errorCode("{\"error\":{\"type\":\"overloaded_error\",\"message\":\"Ali\"}}"))
                .isEqualTo("overloaded_error");
        assertThat(AiClient.errorCode("{\"error\":{\"code\":\"Ali sans casque\"}}")).isEqualTo("sans code");
        assertThat(AiClient.errorCode("<html>Ali</html>")).isEqualTo("sans code");
        assertThat(AiClient.errorCode("")).isEqualTo("sans code");
    }
}
