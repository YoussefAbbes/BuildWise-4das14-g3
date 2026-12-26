package com.dynamika.buildwise.notification.repository;

import com.dynamika.buildwise.notification.model.Site;
import java.util.UUID;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface SiteRepository extends MongoRepository<Site, UUID> {}
