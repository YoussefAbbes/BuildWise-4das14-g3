package com.dynamika.buildwise.evaluation.model;

import java.util.List;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

// ReviewCriteria 1 -- 1 Review, même id. Les cinq notes d'un avis, dans cet ordre :
// qualité, délais, sécurité, autonomie, esprit d'équipe. La note (score) de l'avis n'en est pas déduite.
@Document("review_criteria")
public record ReviewCriteria(@Id UUID reviewId, List<Integer> marks) {}
