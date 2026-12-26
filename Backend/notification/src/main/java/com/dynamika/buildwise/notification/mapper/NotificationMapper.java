package com.dynamika.buildwise.notification.mapper;

import com.dynamika.buildwise.notification.dto.NotificationRequest;
import com.dynamika.buildwise.notification.dto.NotificationResponse;
import com.dynamika.buildwise.notification.model.Notification;
import java.util.UUID;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * Convertit entre les documents (model) et les DTO ; MapStruct écrit NotificationMapperImpl à la compilation.
 * Création : nouvel id, non lu, date de l'appel.
 */
@Mapper(componentModel = "spring")
public abstract class NotificationMapper {

    // MongoDB ne génère pas les UUID : c'est le mapper qui le crée.
    protected UUID newId() {
        return UUID.randomUUID();
    }

    @Mapping(target = "id", expression = "java(newId())")
    @Mapping(target = "read", constant = "false")
    @Mapping(target = "subjectId", ignore = true)
    @Mapping(target = "createdAt", expression = "java(java.time.Instant.now())")
    public abstract Notification toModel(NotificationRequest request);

    public abstract NotificationResponse toResponse(Notification notification);
}
