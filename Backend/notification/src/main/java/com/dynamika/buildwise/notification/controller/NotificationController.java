package com.dynamika.buildwise.notification.controller;

import com.dynamika.buildwise.notification.dto.NotificationRequest;
import com.dynamika.buildwise.notification.dto.NotificationResponse;
import com.dynamika.buildwise.notification.dto.UnreadCountResponse;
import com.dynamika.buildwise.notification.service.INotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/notifications")
@Tag(name = "Notifications", description = "La boîte de réception de chaque utilisateur")
public class NotificationController {
    private static final Logger log = LoggerFactory.getLogger(NotificationController.class);

    private final INotificationService service;
    private final int port;

    public NotificationController(INotificationService service, @Value("${server.port}") int port) {
        this.service = service;
        this.port = port;
    }

    @GetMapping
    @Operation(summary = "Boîte de réception", description = "Du plus récent au plus ancien. unread=true : seulement les non lus.")
    public List<NotificationResponse> inbox(@RequestParam UUID userId, @RequestParam(defaultValue = "false") boolean unread) {
        return service.inbox(userId, unread);
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Nombre de non-lus", description = "Lu à chaque écran (la cloche) : servi par Redis.")
    public UnreadCountResponse unreadCount(@RequestParam UUID userId) {
        return service.unreadCount(userId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Envoyer un message à un utilisateur", description = "Administrateur seulement ; les services passent par RabbitMQ.")
    public NotificationResponse create(@Valid @RequestBody NotificationRequest request) {
        log.info("requête reçue sur le port {}", port);   // pour voir la Gateway alterner entre deux instances
        return service.create(request);
    }

    @PatchMapping("/{id}/read")
    @Operation(summary = "Marquer un message comme lu")
    public NotificationResponse markRead(@PathVariable UUID id) {
        return service.markRead(id);
    }

    @PatchMapping("/read-all")
    @Operation(summary = "Tout marquer comme lu", description = "Renvoie { \"updated\": n }.")
    public Map<String, Integer> markAllRead(@RequestParam UUID userId) {
        return Map.of("updated", service.markAllRead(userId));
    }
}
