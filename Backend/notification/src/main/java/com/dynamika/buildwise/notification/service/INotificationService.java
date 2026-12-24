package com.dynamika.buildwise.notification.service;

import com.dynamika.buildwise.notification.dto.NotificationRequest;
import com.dynamika.buildwise.notification.dto.NotificationResponse;
import com.dynamika.buildwise.notification.dto.UnreadCountResponse;
import java.util.List;
import java.util.UUID;

public interface INotificationService {
    /** Les messages d'un utilisateur, du plus récent au plus ancien ; unreadOnly : seulement les non lus. */
    List<NotificationResponse> inbox(UUID userId, boolean unreadOnly);

    /** Lu dans Redis ; recalculé depuis MongoDB si la clé manque ou si Redis est éteint. */
    UnreadCountResponse unreadCount(UUID userId);

    NotificationResponse create(NotificationRequest request);

    NotificationResponse markRead(UUID id);

    /** Renvoie le nombre de messages passés à lu. */
    int markAllRead(UUID userId);
}
