package com.dynamika.buildwise.identity.events;

/** Un compte vient d'être supprimé : il n'y a plus personne à prévenir. */
public record UserDeleted(String userId) implements BuildwiseEvent {
    @Override
    public String eventName() {
        return "user.deleted";
    }
}
