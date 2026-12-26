package com.dynamika.buildwise.workforce.events;

import com.dynamika.buildwise.workforce.repository.AssignmentRepository;
import com.dynamika.buildwise.workforce.repository.TimesheetRepository;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Une tâche supprimée emporte ses affectations et ses heures : sinon l'ouvrier reste pris et ne peut plus être supprimé. */
@Component
@ConditionalOnProperty(name = "buildwise.events.enabled", havingValue = "true")
public class TaskEventListener {
    private final AssignmentRepository assignments;
    private final TimesheetRepository timesheets;

    public TaskEventListener(AssignmentRepository assignments, TimesheetRepository timesheets) {
        this.assignments = assignments;
        this.timesheets = timesheets;
    }

    @RabbitListener(queues = EventsConfig.TASK_DELETED_QUEUE)
    public void onTaskDeleted(TaskDeleted event) {
        if (event.taskId() != null) {
            assignments.deleteByTaskId(event.taskId());
            timesheets.deleteByTaskId(event.taskId());
        }
    }
}
