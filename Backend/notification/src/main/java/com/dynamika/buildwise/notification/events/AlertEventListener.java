package com.dynamika.buildwise.notification.events;

import com.dynamika.buildwise.notification.model.Recipient;
import com.dynamika.buildwise.notification.model.Site;
import com.dynamika.buildwise.notification.repository.RecipientRepository;
import com.dynamika.buildwise.notification.repository.SiteRepository;
import com.dynamika.buildwise.notification.service.AlertService;
import com.dynamika.buildwise.notification.service.AlertService.Message;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

/**
 * Tâche en retard, budget dépassé, stock bas, pénurie signalée, sécurité d'un ouvrier : qui est prévenu, et avec quels mots.
 * N'existe que si buildwise.events.enabled=true.
 */
@Component
@ConditionalOnProperty(name = "buildwise.events.enabled", havingValue = "true")
public class AlertEventListener {
    private static final String PM = "PROJECT_MANAGER";
    private static final String SITE = "SITE_MANAGER";
    private static final String ACHATS = "PURCHASING_MANAGER";
    private static final String DIR = "EXECUTIVE";

    private final AlertService alerts;
    private final RecipientRepository recipients;
    private final SiteRepository sites;

    public AlertEventListener(AlertService alerts, RecipientRepository recipients, SiteRepository sites) {
        this.alerts = alerts;
        this.recipients = recipients;
        this.sites = sites;
    }

    // ---- Qui travaille où
    @RabbitListener(queues = EventsConfig.USER_UPSERTED_QUEUE)
    public void onUserUpserted(UserUpserted e) {
        if (e.userId() != null) {
            recipients.save(new Recipient(e.userId(), e.companyId(), e.role()));
        }
    }

    @RabbitListener(queues = EventsConfig.USER_DELETED_QUEUE)
    public void onUserDeleted(UserUpserted e) {
        if (e.userId() != null) {
            recipients.deleteById(e.userId());
        }
    }

    @RabbitListener(queues = EventsConfig.PROJECT_UPSERTED_QUEUE)
    public void onProjectUpserted(ProjectUpserted e) {
        if (e.projectId() != null) {
            sites.save(new Site(e.projectId(), e.name(), e.companyId()));
        }
    }

    @RabbitListener(queues = EventsConfig.PROJECT_DELETED_QUEUE)
    public void onProjectDeleted(ProjectUpserted e) {
        if (e.projectId() != null) {
            sites.deleteById(e.projectId());
            alerts.clearProject(e.projectId());
        }
    }

    // ---- Tâches
    @RabbitListener(queues = EventsConfig.TASK_DELAYED_QUEUE)
    public void onTaskDelayed(TaskDelayed e) {
        Site site = site(e.projectId());
        alerts.raise("task:" + e.taskId(), site.projectId(), site.companyId(), Set.of(PM, SITE),
                new Message("TASK_DELAYED", "Tâche en retard", "%s : %s devait être finie il y a %d jour%s.".formatted(
                        site.name(), e.taskName() == null ? "une tâche" : "«\u00a0" + e.taskName() + "\u00a0»", e.daysLate(),
                        e.daysLate() > 1 ? "s" : ""), e.taskId()));
    }

    @RabbitListener(queues = EventsConfig.TASK_UPSERTED_QUEUE)
    public void onTaskUpserted(TaskUpserted e) {
        if ("DONE".equals(e.status()) || e.plannedEnd() != null && !e.plannedEnd().isBefore(LocalDate.now())) {
            alerts.clear("task:" + e.taskId());
        }
    }

    @RabbitListener(queues = EventsConfig.TASK_DELETED_QUEUE)
    public void onTaskDeleted(TaskUpserted e) {
        alerts.clear("task:" + e.taskId());
    }

    // ---- Budget
    @RabbitListener(queues = EventsConfig.BUDGET_OVERRUN_QUEUE)
    public void onBudgetOverrun(BudgetOverrun e) {
        Site site = site(e.projectId());
        alerts.raise("budget:" + e.projectId(), site.projectId(), site.companyId(), Set.of(PM, DIR),
                new Message("BUDGET_OVERRUN_RISK", "Budget dépassé", "%s : coût final estimé à %s DT pour un budget de %s DT."
                        .formatted(site.name(), number(e.projection()), number(e.budget())), e.projectId()));
    }

    @RabbitListener(queues = EventsConfig.BUDGET_OVERRUN_CLEARED_QUEUE)
    public void onBudgetOverrunCleared(BudgetOverrun e) {
        alerts.clear("budget:" + e.projectId());
    }

    // ---- Matériaux
    @RabbitListener(queues = EventsConfig.LOW_STOCK_QUEUE)
    public void onLowStock(MaterialAlert e) {
        Site site = site(e.projectId());
        alerts.raise(stock(e), site.projectId(), site.companyId(), Set.of(PM, ACHATS),
                new Message("LOW_STOCK", "Stock bas", "%s : %s, il reste %s pour un seuil de %s.".formatted(site.name(),
                        e.name(), quantity(e.quantity(), e.unit()), number(e.threshold())), e.materialId()));
    }

    @RabbitListener(queues = EventsConfig.STOCK_RESTORED_QUEUE)
    public void onStockRestored(MaterialAlert e) {
        alerts.clear(stock(e));
    }

    // Signalée par une personne du chantier : chaque signalement prévient, même si le stock est déjà connu comme bas.
    @RabbitListener(queues = EventsConfig.SHORTAGE_QUEUE)
    public void onShortage(MaterialAlert e, @Header(name = AmqpHeaders.MESSAGE_ID, required = false) String messageId) {
        Site site = site(e.projectId());
        alerts.tell("shortage:" + (messageId == null ? e : messageId), site.companyId(), Set.of(PM, ACHATS),
                new Message("MATERIAL_SHORTAGE", "Pénurie signalée", "%s : %s, il manque %s.".formatted(site.name(),
                        e.name() == null ? "un matériau" : e.name(), quantity(e.missing(), e.unit())),
                        e.materialId()));
    }

    // ---- Sécurité : SafetyAlert à l'enregistrement de l'avis, SafetyReminder tant que cela dure ; un message par avis,
    // et un nouveau si la note est corrigée puis rebaissée
    @RabbitListener(queues = EventsConfig.SAFETY_QUEUE)
    public void onSafety(SafetyAlert e) {
        UUID company = e.companyId() != null ? e.companyId() : site(e.projectId()).companyId();
        String where = sites.findById(e.projectId()).map(s -> " sur " + s.name()).orElse("");
        alerts.raise("safety:" + e.workerId() + ":" + e.reviewId(), e.projectId(), company, Set.of(PM, SITE),
                new Message("WORKER_SAFETY", "Alerte sécurité", "%s a reçu %d sur 5 en sécurité%s.".formatted(
                        e.fullName() == null ? "Un ouvrier" : e.fullName(), e.mark(), where), e.workerId()));
    }

    @RabbitListener(queues = EventsConfig.SAFETY_CLEARED_QUEUE)
    public void onSafetyCleared(SafetyAlert e) {
        alerts.clearAll("safety:" + e.workerId() + ":");
    }

    private static String stock(MaterialAlert e) {
        return "stock:" + e.projectId() + ":" + e.materialId();
    }

    // Chantier pas encore connu : le message est réessayé, et le service le redira bientôt.
    private Site site(UUID projectId) {
        return sites.findById(projectId)
                .orElseThrow(() -> new IllegalStateException("chantier pas encore connu : " + projectId));
    }

    // « 140 sacs », « 3 sacs 50 kg », mais « 0,8 barre » et « 12 m³ » : un symbole ne s'accorde pas.
    private static String quantity(BigDecimal n, String unit) {
        String word = unit == null ? "" : unit;
        if (n != null && n.compareTo(BigDecimal.valueOf(2)) >= 0) {
            word = word.replaceFirst("^(\\p{L}{2,}[\\p{L}&&[^sxz]])(?= |$)", "$1s");
        }
        return (number(n) + " " + word).strip();
    }

    private static String number(BigDecimal n) {
        return n == null ? "?" : NumberFormat.getNumberInstance(Locale.FRANCE).format(n.setScale(2, RoundingMode.HALF_UP));
    }
}
