package com.dynamika.buildwise.evaluation.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.dynamika.buildwise.evaluation.client.WorkforceClient;
import com.dynamika.buildwise.evaluation.dto.WorkerDto;
import com.dynamika.buildwise.evaluation.exception.NotFoundException;
import com.dynamika.buildwise.evaluation.exception.UpstreamException;
import com.dynamika.buildwise.evaluation.model.KnownWorker;
import com.dynamika.buildwise.evaluation.repository.KnownWorkerRepository;
import com.dynamika.buildwise.evaluation.service.KnownWorkerService;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

// workforce et MongoDB sont simulés ; l'appelant est de l'entreprise MINE.
class CompanyScopeTest {
    private static final UUID MINE = UUID.randomUUID();
    private static final UUID OTHER = UUID.randomUUID();
    private static final UUID ALI = UUID.randomUUID();
    private static final UUID SAMI = UUID.randomUUID();
    private static final UUID STRANGER = UUID.randomUUID();
    private static final UpstreamException DOWN = new UpstreamException(HttpStatus.SERVICE_UNAVAILABLE, "éteint");

    private final WorkforceClient workforce = mock(WorkforceClient.class);
    private final KnownWorkerRepository copies = mock(KnownWorkerRepository.class);
    private final CompanyScope scope = new CompanyScope(workforce, new KnownWorkerService(copies));

    @BeforeEach
    void signIn() {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                Jwt.withTokenValue("t").header("alg", "none").claim("companyId", MINE.toString()).build()));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    private void copy(UUID worker, UUID company) {
        when(copies.findById(worker)).thenReturn(Optional.of(new KnownWorker(worker, "Ali", company)));
    }

    @Test
    void workforceAnswerIsRemembered() {
        when(workforce.worker(ALI)).thenReturn(new WorkerDto(ALI, "Ali", MINE));

        assertThat(scope.seesWorker(ALI)).isTrue();
        verify(copies).save(new KnownWorker(ALI, "Ali", MINE));
    }

    @Test
    void anotherCompanyIsHiddenEvenWhenWorkforceDoesNotCheckTheToken() {
        when(workforce.worker(ALI)).thenReturn(new WorkerDto(ALI, "Ali", OTHER));

        assertThat(scope.seesWorker(ALI)).isFalse();
        assertThatThrownBy(() -> scope.requireWorker(ALI)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void aWorkerWithoutCompanyIsHiddenAndNotRemembered() {
        when(workforce.worker(ALI)).thenReturn(new WorkerDto(ALI, "Ali", null));

        assertThat(scope.seesWorker(ALI)).isFalse();
        verify(copies, never()).save(any());
    }

    @Test
    void theCopyDecidesWhenWorkforceIsDown() {
        when(workforce.worker(any())).thenThrow(DOWN);
        copy(ALI, MINE);
        copy(SAMI, OTHER);

        assertThat(scope.seesWorker(ALI)).isTrue();
        assertThat(scope.seesWorker(SAMI)).isFalse();
        assertThatThrownBy(() -> scope.seesWorker(STRANGER)).isSameAs(DOWN);
    }

    @Test
    void aListAsksADeadWorkforceOnceAndLeavesUnknownWorkersOut() {
        when(workforce.worker(any())).thenThrow(DOWN);
        copy(ALI, MINE);
        copy(SAMI, OTHER);

        assertThat(scope.visible(List.of(STRANGER, ALI, SAMI, ALI), Function.identity())).containsExactly(ALI, ALI);
        verify(workforce, times(1)).worker(any());
    }

    @Test
    void aListWithNothingKnownIsStill503() {
        when(workforce.worker(any())).thenThrow(DOWN);

        assertThatThrownBy(() -> scope.visible(List.of(STRANGER), Function.identity())).isSameAs(DOWN);
        assertThat(scope.visible(List.<UUID>of(), Function.identity())).isEmpty();
    }

    @Test
    void aRefusalNeverUsesTheCopy() {
        UpstreamException refused = new UpstreamException(HttpStatus.FORBIDDEN, "interdit");
        when(workforce.worker(any())).thenThrow(refused);
        copy(ALI, MINE);

        assertThatThrownBy(() -> scope.seesWorker(ALI)).isSameAs(refused);
        assertThatThrownBy(() -> scope.visible(List.of(ALI), Function.identity())).isSameAs(refused);
    }

    @Test
    void aWriteNeverUsesTheCopy() {
        when(workforce.worker(ALI)).thenThrow(DOWN);
        copy(ALI, MINE);

        assertThatThrownBy(() -> scope.requireWorker(ALI)).isSameAs(DOWN);
    }

    @Test
    void a404ForgetsOnlyOurOwnCopy() {
        when(workforce.worker(any())).thenThrow(new NotFoundException("ouvrier inconnu"));
        copy(ALI, MINE);
        copy(SAMI, OTHER);

        assertThat(scope.seesWorker(ALI)).isFalse();
        assertThat(scope.seesWorker(SAMI)).isFalse();
        verify(copies).deleteById(ALI);
        verify(copies, never()).deleteById(SAMI);
    }

    @Test
    void withoutTokenNothingIsAsked() {
        SecurityContextHolder.clearContext();

        assertThat(scope.visible(List.of(ALI), Function.identity())).containsExactly(ALI);
        scope.requireWorker(ALI);
        verifyNoInteractions(workforce, copies);
    }
}
