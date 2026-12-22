package com.dynamika.buildwise.evaluation.repository;

import com.dynamika.buildwise.evaluation.model.KnownWorker;
import java.util.UUID;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface KnownWorkerRepository extends MongoRepository<KnownWorker, UUID> {}
