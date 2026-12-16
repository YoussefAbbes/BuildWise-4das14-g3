package com.dynamika.buildwise.evaluation.events;

/**
 * Un fait que les autres services peuvent vouloir connaître. Le service l'annonce avec
 * ApplicationEventPublisher.publishEvent(...) sans rien savoir de RabbitMQ ; EventRelay le transmet.
 */
public interface BuildwiseEvent {
    /** Le nom public de l'événement, par exemple "project.upserted". */
    String eventName();
}
