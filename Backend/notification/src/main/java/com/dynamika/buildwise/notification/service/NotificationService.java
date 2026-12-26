package com.dynamika.buildwise.notification.service;

import com.dynamika.buildwise.notification.dto.NotificationRequest;
import com.dynamika.buildwise.notification.dto.NotificationResponse;
import com.dynamika.buildwise.notification.dto.UnreadCountResponse;
import com.dynamika.buildwise.notification.exception.NotFoundException;
import com.dynamika.buildwise.notification.mapper.NotificationMapper;
import com.dynamika.buildwise.notification.model.Notification;
import com.dynamika.buildwise.notification.repository.NotificationRepository;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Redis garde le compteur de non-lus, effacé à chaque écriture ; MongoDB reste la source de vérité.
 * Redis éteint : on compte dans MongoDB.
 */
@Service
public class NotificationService implements INotificationService {
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    static final Duration COUNTER_TTL = Duration.ofMinutes(10);

    private final NotificationRepository notifications;
    private final NotificationMapper mapper;
    private final StringRedisTemplate redis;

    public NotificationService(NotificationRepository notifications, NotificationMapper mapper, StringRedisTemplate redis) {
        this.notifications = notifications;
        this.mapper = mapper;
        this.redis = redis;
    }

    public static String counterKey(UUID userId) {
        return "notification:unread:" + userId;
    }

    @Override
    public List<NotificationResponse> inbox(UUID userId, boolean unreadOnly) {
        List<Notification> found = unreadOnly
                ? notifications.findByUserIdAndReadFalseOrderByCreatedAtDesc(userId)
                : notifications.findByUserIdOrderByCreatedAtDesc(userId);
        return found.stream().map(mapper::toResponse).toList();
    }

    @Override
    public UnreadCountResponse unreadCount(UUID userId) {
        String key = counterKey(userId);
        try {
            String cached = redis.opsForValue().get(key);
            if (cached != null) return new UnreadCountResponse(userId, Long.parseLong(cached));
            long unread = notifications.countByUserIdAndReadFalse(userId);
            redis.opsForValue().set(key, Long.toString(unread), COUNTER_TTL);
            return new UnreadCountResponse(userId, unread);
        } catch (DataAccessException e) {
            log.warn("Redis indisponible, compteur lu dans MongoDB : {}", e.getMessage());
            return new UnreadCountResponse(userId, notifications.countByUserIdAndReadFalse(userId));
        }
    }

    @Override
    public NotificationResponse create(NotificationRequest request) {
        Notification saved = notifications.save(mapper.toModel(request));
        evict(saved.userId());
        return mapper.toResponse(saved);
    }

    @Override
    public NotificationResponse markRead(UUID id) {
        Notification n = notifications.findById(id)
                .orElseThrow(() -> new NotFoundException("notification introuvable : " + id));
        if (n.read()) return mapper.toResponse(n);
        Notification saved = notifications.save(read(n));
        evict(saved.userId());
        return mapper.toResponse(saved);
    }

    @Override
    public int markAllRead(UUID userId) {
        List<Notification> unread = notifications.findByUserIdAndReadFalseOrderByCreatedAtDesc(userId);
        if (unread.isEmpty()) return 0;
        notifications.saveAll(unread.stream().map(NotificationService::read).toList());
        evict(userId);
        return unread.size();
    }

    /** Écrit un message dont l'id est fixé par son sujet : le même message redemandé ne revient pas, et reste lu s'il l'a été. */
    public void createOnce(Notification notification) {
        if (!notifications.existsById(notification.id())) {
            notifications.save(notification);
            evict(notification.userId());
        }
    }

    private static Notification read(Notification n) {
        return new Notification(n.id(), n.userId(), n.type(), n.title(), n.message(), true, n.subjectId(), n.createdAt());
    }

    private void evict(UUID userId) {
        try {
            redis.delete(counterKey(userId));
        } catch (DataAccessException e) {
            log.warn("Redis indisponible, compteur non effacé (périmé au plus {}) : {}", COUNTER_TTL, e.getMessage());
        }
    }
}
