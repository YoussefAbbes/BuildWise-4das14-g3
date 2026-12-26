package com.dynamika.buildwise.notification.repository;

import com.dynamika.buildwise.notification.model.Recipient;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface RecipientRepository extends MongoRepository<Recipient, UUID> {
    List<Recipient> findByCompanyIdAndRoleIn(UUID companyId, Collection<String> roles);
}
