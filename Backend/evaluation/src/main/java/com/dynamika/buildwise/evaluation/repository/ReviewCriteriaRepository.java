package com.dynamika.buildwise.evaluation.repository;

import com.dynamika.buildwise.evaluation.model.ReviewCriteria;
import java.util.UUID;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ReviewCriteriaRepository extends MongoRepository<ReviewCriteria, UUID> {}
