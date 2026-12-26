package com.dynamika.buildwise.evaluation.service;

import com.dynamika.buildwise.evaluation.events.SafetyCleared;
import com.dynamika.buildwise.evaluation.events.SafetyReminder;
import com.dynamika.buildwise.evaluation.model.KnownWorker;
import com.dynamika.buildwise.evaluation.model.Review;
import com.dynamika.buildwise.evaluation.model.ReviewCriteria;
import com.dynamika.buildwise.evaluation.repository.ReviewCriteriaRepository;
import com.dynamika.buildwise.evaluation.repository.ReviewRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

/** La sécurité d'un ouvrier est celle de son dernier avis noté, comme sur la page Alertes. */
@Service
public class SafetyWatch {
    static final int SAFETY = 2;   // la place de la sécurité dans les cinq notes (voir ReviewCriteria)
    static final int LOW = 2;
    private final ReviewRepository reviews;
    private final ReviewCriteriaRepository criteria;
    private final KnownWorkerService known;
    private final ApplicationEventPublisher events;

    public SafetyWatch(ReviewRepository reviews, ReviewCriteriaRepository criteria, KnownWorkerService known,
                       ApplicationEventPublisher events) {
        this.reviews = reviews;
        this.criteria = criteria;
        this.known = known;
        this.events = events;
    }

    static boolean isLow(List<Integer> marks) {
        return marks.get(SAFETY) <= LOW;
    }

    /** Après un avis corrigé ou supprimé : dit que l'alerte est finie, si elle l'est. */
    public void recheck(UUID workerId) {
        if (latestLow(reviews.findByWorkerId(workerId)).isEmpty()) {
            events.publishEvent(new SafetyCleared(workerId));
        }
    }

    public void remindAll() {
        reviews.findAll().stream().collect(Collectors.groupingBy(Review::workerId)).values()
                .forEach(mine -> latestLow(mine).forEach((review, mark) -> {
                    KnownWorker worker = known.find(review.workerId()).orElse(new KnownWorker(review.workerId(), null, null));
                    events.publishEvent(new SafetyReminder(review.id(), worker.workerId(), worker.fullName(),
                            worker.companyId(), review.projectId(), mark));
                }));
    }

    // Le dernier avis noté et sa note de sécurité si elle est basse ; vide sinon.
    private Map<Review, Integer> latestLow(List<Review> mine) {
        Map<UUID, ReviewCriteria> marks = criteria.findAllById(mine.stream().map(Review::id).toList()).stream()
                .collect(Collectors.toMap(ReviewCriteria::reviewId, Function.identity()));
        return mine.stream().filter(r -> marks.containsKey(r.id())).max(Comparator.comparing(Review::createdAt))
                .filter(r -> isLow(marks.get(r.id()).marks()))
                .map(r -> Map.of(r, marks.get(r.id()).marks().get(SAFETY))).orElse(Map.of());
    }
}
