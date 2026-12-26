package com.dynamika.buildwise.budget.events;

import com.dynamika.buildwise.budget.service.BudgetLineService;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Ce qui change une estimation sans passer par une dépense : l'avancement annoncé par planning, et un contrôle tous les quarts d'heure. */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "buildwise.events.enabled", havingValue = "true")
public class OverrunWatch {
    private final BudgetLineService budget;

    public OverrunWatch(BudgetLineService budget) {
        this.budget = budget;
    }

    @RabbitListener(queues = EventsConfig.PROJECT_PROGRESS_QUEUE)
    public void onProjectProgressed(ProjectProgressed event) {
        if (event.projectId() != null && event.progress() != null) {
            budget.progressed(event.projectId(), event.progress());
        }
    }

    @Scheduled(initialDelayString = "${buildwise.events.announce-delay:PT45S}", fixedDelayString = "${buildwise.events.announce-every:PT15M}")
    public void checkAll() {
        budget.checkAll();
    }
}
