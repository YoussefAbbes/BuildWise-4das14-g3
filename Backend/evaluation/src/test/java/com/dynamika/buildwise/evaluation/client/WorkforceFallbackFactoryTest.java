package com.dynamika.buildwise.evaluation.client;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dynamika.buildwise.evaluation.exception.NotFoundException;
import com.dynamika.buildwise.evaluation.exception.UpstreamException;
import feign.FeignException;
import feign.Request;
import feign.codec.DecodeException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

// Tests unitaires : chaque échec de l'appel à workforce donne le bon code HTTP d'evaluation.
class WorkforceFallbackFactoryTest {
    private static final UUID WORKER = UUID.fromString("a0000000-0000-0000-0000-000000000001");
    private static final Request REQUEST = Request.create(Request.HttpMethod.GET, "http://workforce/workers/" + WORKER,
            Map.of(), null, StandardCharsets.UTF_8, null);

    private final WorkforceFallbackFactory factory = new WorkforceFallbackFactory();

    private void assertStatus(Throwable cause, HttpStatus expected) {
        assertThatThrownBy(() -> factory.create(cause).worker(WORKER))
                .isInstanceOfSatisfying(UpstreamException.class, e -> org.assertj.core.api.Assertions
                        .assertThat(e.status()).isEqualTo(expected));
    }

    @Test
    void unknownWorkerGives404() {
        FeignException cause = new FeignException.NotFound("not found", REQUEST, null, Map.of());
        assertThatThrownBy(() -> factory.create(cause).worker(WORKER)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void missingTokenGives401() {
        assertStatus(new FeignException.Unauthorized("unauthorized", REQUEST, null, Map.of()), HttpStatus.UNAUTHORIZED);
    }

    @Test
    void forbiddenGives403() {
        assertStatus(new FeignException.Forbidden("forbidden", REQUEST, null, Map.of()), HttpStatus.FORBIDDEN);
    }

    @Test
    void unreadableAnswerGives502() {
        assertStatus(new DecodeException(200, "bad json", REQUEST), HttpStatus.BAD_GATEWAY);
    }

    @Test
    void anyOtherFailureGives503() {
        assertStatus(new RuntimeException("connect timed out"), HttpStatus.SERVICE_UNAVAILABLE);
    }
}
