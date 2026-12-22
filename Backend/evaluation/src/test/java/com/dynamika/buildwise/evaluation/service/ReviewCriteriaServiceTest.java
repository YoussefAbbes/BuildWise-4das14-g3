package com.dynamika.buildwise.evaluation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.dynamika.buildwise.evaluation.dto.ReviewResponse;
import com.dynamika.buildwise.evaluation.events.ReviewCriteriaSaved;
import com.dynamika.buildwise.evaluation.events.SafetyAlert;
import com.dynamika.buildwise.evaluation.model.KnownWorker;
import com.dynamika.buildwise.evaluation.model.ReviewCriteria;
import com.dynamika.buildwise.evaluation.repository.ReviewCriteriaRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReviewCriteriaServiceTest {
    private static final UUID REVIEW = UUID.randomUUID(), ALI = UUID.randomUUID(), COMPANY = UUID.randomUUID(),
            PROJECT = UUID.randomUUID();

    private final ReviewCriteriaRepository criteria = mock(ReviewCriteriaRepository.class);
    private final IReviewService reviews = mock(IReviewService.class);
    private final KnownWorkerService known = mock(KnownWorkerService.class);
    private final List<Object> events = new ArrayList<>();
    private final ReviewCriteriaService service = new ReviewCriteriaService(criteria, reviews, known, events::add);

    @BeforeEach
    void anExistingReview() {
        when(reviews.findForWrite(REVIEW)).thenReturn(
                new ReviewResponse(REVIEW, ALI, UUID.randomUUID(), PROJECT, 4, "", UUID.randomUUID(), Instant.now()));
        when(known.find(ALI)).thenReturn(Optional.of(new KnownWorker(ALI, "Ali", COMPANY)));
        when(criteria.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void lowSafetyRaisesAnAlert() {
        service.save(REVIEW, List.of(5, 5, 2, 5, 5));
        assertThat(events).containsExactly(new ReviewCriteriaSaved(REVIEW, ALI),
                new SafetyAlert(REVIEW, ALI, "Ali", COMPANY, PROJECT, 2));
    }

    @Test
    void otherLowMarksRaiseNoAlert() {
        service.save(REVIEW, List.of(1, 1, 3, 1, 1));
        assertThat(events).containsExactly(new ReviewCriteriaSaved(REVIEW, ALI));
    }

    @Test
    void correctingAnAlreadyLowReviewDoesNotAlertAgain() {
        when(criteria.findById(REVIEW)).thenReturn(Optional.of(new ReviewCriteria(REVIEW, List.of(4, 4, 1, 4, 4))));
        service.save(REVIEW, List.of(4, 4, 2, 4, 4));
        assertThat(events).containsExactly(new ReviewCriteriaSaved(REVIEW, ALI));
    }

    @Test
    void unknownWorkerStillRaisesTheAlert() {
        when(known.find(ALI)).thenReturn(Optional.empty());
        service.save(REVIEW, List.of(4, 4, 1, 4, 4));
        assertThat(events).contains(new SafetyAlert(REVIEW, ALI, null, null, PROJECT, 1));
    }
}
