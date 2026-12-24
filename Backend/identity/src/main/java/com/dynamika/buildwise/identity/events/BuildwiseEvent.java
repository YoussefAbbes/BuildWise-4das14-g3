package com.dynamika.buildwise.identity.events;

/**
 * Un fait que les autres services peuvent vouloir connaître. Le service l'annonce avec
 * ApplicationEventPublisher.publishEvent(...) sans rien savoir de RabbitMQ ; EventRelay le transmet.
 */
public interface BuildwiseEvent {
    /** Le nom public de l'événement, par exemple "user.registered". */
    String eventName();
}
