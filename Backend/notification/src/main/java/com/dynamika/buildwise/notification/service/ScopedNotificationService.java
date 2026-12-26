package com.dynamika.buildwise.notification.service;

import com.dynamika.buildwise.notification.dto.NotificationRequest;
import com.dynamika.buildwise.notification.dto.NotificationResponse;
import com.dynamika.buildwise.notification.dto.UnreadCountResponse;
import com.dynamika.buildwise.notification.exception.NotFoundException;
import com.dynamika.buildwise.notification.repository.NotificationRepository;
import com.dynamika.buildwise.notification.security.RoleRules;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Primary;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

/**
 * Décorateur de NotificationService : chacun ne lit que sa propre boîte (userId = "sub" du jeton).
 * Sans jeton (sécurité éteinte, événement RabbitMQ) : aucune limite.
 */
@Service
@Primary   // le contrôleur et le listener demandent INotificationService : ils reçoivent celui-ci
public class ScopedNotificationService implements INotificationService {
    private final NotificationService delegate;
    private final NotificationRepository notifications;

    public ScopedNotificationService(NotificationService delegate, NotificationRepository notifications) {
        this.delegate = delegate;
        this.notifications = notifications;
    }

    @Override
    public List<NotificationResponse> inbox(UUID userId, boolean unreadOnly) {
        checkOwn(userId);
        return delegate.inbox(userId, unreadOnly);
    }

    @Override
    public UnreadCountResponse unreadCount(UUID userId) {
        checkOwn(userId);
        return delegate.unreadCount(userId);
    }

    // Le listener ou l'administrateur écrit à n'importe quel utilisateur (voir security/RoleRules).
    @Override
    public NotificationResponse create(NotificationRequest request) {
        return delegate.create(request);
    }

    // Le message d'un autre répond 404, comme s'il n'existait pas ; un id inconnu : le 404 du délégué.
    @Override
    public NotificationResponse markRead(UUID id) {
        if (RoleRules.token().isPresent()) {
            notifications.findById(id).filter(n -> !isCaller(n.userId())).ifPresent(n -> {
                throw new NotFoundException("notification introuvable : " + id);
            });
        }
        return delegate.markRead(id);
    }

    @Override
    public int markAllRead(UUID userId) {
        checkOwn(userId);
        return delegate.markAllRead(userId);
    }

    private static void checkOwn(UUID userId) {
        if (!isCaller(userId)) {
            throw new AccessDeniedException("Vous ne pouvez consulter que vos propres notifications.");
        }
    }

    private static boolean isCaller(UUID userId) {
        return RoleRules.token().map(token -> userId.toString().equalsIgnoreCase(token.getSubject())).orElse(true);
    }
}
