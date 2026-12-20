package com.dynamika.buildwise.notification.events;

import com.dynamika.buildwise.notification.dto.NotificationRequest;
import com.dynamika.buildwise.notification.service.INotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Transforme les événements reçus en messages dans la boîte de réception, par le même service que POST /notifications.
 * N'existe que si buildwise.events.enabled=true.
 */
@Component
@ConditionalOnProperty(name = "buildwise.events.enabled", havingValue = "true")
public class NotificationEventListener {
    private static final Logger log = LoggerFactory.getLogger(NotificationEventListener.class);

    private final INotificationService notifications;

    public NotificationEventListener(INotificationService notifications) {
        this.notifications = notifications;
    }

    // ponytail: pas de dédoublonnage. Un événement livré deux fois donne deux messages de bienvenue ;
    // garder les messageId déjà traités si cela devient gênant.
    @RabbitListener(queues = EventsConfig.USER_REGISTERED_QUEUE)
    public void onUserRegistered(UserRegistered event) {
        if (event.userId() == null) {
            log.warn("UserRegistered sans userId, ignoré : {}", event);
            return;
        }
        notifications.create(new NotificationRequest(event.userId(), "USER_REGISTERED", "Bienvenue sur BuildWise",
                "Votre compte " + event.email() + " est prêt."));
    }
}
