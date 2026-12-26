package com.dynamika.buildwise.evaluation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dynamika.buildwise.evaluation.client.WorkforceClient;
import com.dynamika.buildwise.evaluation.dto.ReviewResponse;
import com.dynamika.buildwise.evaluation.dto.ReviewUpdateRequest;
import com.dynamika.buildwise.evaluation.dto.WorkerDto;
import com.dynamika.buildwise.evaluation.exception.NotFoundException;
import com.dynamika.buildwise.evaluation.exception.UpstreamException;
import com.dynamika.buildwise.evaluation.model.KnownWorker;
import com.dynamika.buildwise.evaluation.repository.KnownWorkerRepository;
import com.dynamika.buildwise.evaluation.repository.ReviewCriteriaRepository;
import com.dynamika.buildwise.evaluation.repository.ReviewRepository;
import com.dynamika.buildwise.evaluation.security.CompanyScope;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

// La copie locale dit que l'ouvrier est de l'entreprise de l'appelant : elle suffit pour lire, jamais pour écrire.
class ScopedReviewServiceTest {
    private static final UUID MINE = UUID.randomUUID();
    private static final UUID ALI = UUID.randomUUID();
    private static final UUID REVIEW = UUID.randomUUID();
    private static final UpstreamException DOWN = new UpstreamException(HttpStatus.SERVICE_UNAVAILABLE, "éteint");
    private static final ReviewUpdateRequest EDIT = new ReviewUpdateRequest(1, "");

    private final ReviewService delegate = mock(ReviewService.class);
    private final WorkforceClient workforce = mock(WorkforceClient.class);
    private final KnownWorkerRepository copies = mock(KnownWorkerRepository.class);
    private final ReviewCriteriaRepository criteria = mock(ReviewCriteriaRepository.class);
    private final KnownWorkerService known = new KnownWorkerService(copies);
    private final SafetyWatch safety = new SafetyWatch(mock(ReviewRepository.class), criteria, known, event -> { });
    private final ScopedReviewService service =
            new ScopedReviewService(delegate, new CompanyScope(workforce, known), criteria, safety);
    private final ReviewCriteriaService marks = new ReviewCriteriaService(criteria, service, known, safety, event -> { });

    @BeforeEach
    void aReviewWhoseWorkerIsInTheCopy() {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                Jwt.withTokenValue("t").header("alg", "none").claim("companyId", MINE.toString()).build()));
        when(delegate.findById(REVIEW)).thenReturn(new ReviewResponse(REVIEW, ALI, UUID.randomUUID(),
                UUID.randomUUID(), 4, "", UUID.randomUUID(), Instant.now()));
        when(copies.findById(ALI)).thenReturn(Optional.of(new KnownWorker(ALI, "Ali", MINE)));
        when(criteria.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void workforceDownAllowsReadingButNoWrite() {
        when(workforce.worker(ALI)).thenThrow(DOWN);

        assertThat(service.findById(REVIEW).workerId()).isEqualTo(ALI);
        assertThatThrownBy(() -> service.update(REVIEW, EDIT)).isSameAs(DOWN);
        assertThatThrownBy(() -> service.delete(REVIEW)).isSameAs(DOWN);
        assertThatThrownBy(() -> marks.save(REVIEW, List.of(4, 4, 4, 4, 4))).isSameAs(DOWN);
        nothingWasWritten();
    }

    @Test
    void anotherCompanyGets404OnEveryWrite() {
        when(workforce.worker(ALI)).thenReturn(new WorkerDto(ALI, "Ali", UUID.randomUUID()));

        assertThatThrownBy(() -> service.update(REVIEW, EDIT)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.delete(REVIEW)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> marks.save(REVIEW, List.of(4, 4, 4, 4, 4))).isInstanceOf(NotFoundException.class);
        nothingWasWritten();
    }

    @Test
    void ourOwnCompanyMayWrite() {
        when(workforce.worker(ALI)).thenReturn(new WorkerDto(ALI, "Ali", MINE));

        service.update(REVIEW, EDIT);
        marks.save(REVIEW, List.of(4, 4, 4, 4, 4));
        service.delete(REVIEW);

        verify(delegate).update(REVIEW, EDIT);
        verify(delegate).delete(REVIEW);
        verify(criteria).save(any());
    }

    private void nothingWasWritten() {
        verify(delegate, never()).update(any(), any());
        verify(delegate, never()).delete(any());
        verify(criteria, never()).save(any());
        verify(criteria, never()).deleteById(any());
    }
}
