package com.dynamika.buildwise.workforce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dynamika.buildwise.workforce.dto.AssignmentRequest;
import com.dynamika.buildwise.workforce.dto.AssignmentResponse;
import com.dynamika.buildwise.workforce.dto.TaskDto;
import com.dynamika.buildwise.workforce.exception.ConflictException;
import com.dynamika.buildwise.workforce.mapper.WorkforceMapper;
import com.dynamika.buildwise.workforce.model.Assignment;
import com.dynamika.buildwise.workforce.repository.AssignmentRepository;
import com.dynamika.buildwise.workforce.repository.WorkerRepository;
import com.dynamika.buildwise.workforce.service.AssignmentService;
import com.dynamika.buildwise.workforce.service.IPlanningService;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AssignmentPlanningTests {
    private final AssignmentRepository assignments = mock(AssignmentRepository.class);
    private final WorkerRepository workers = mock(WorkerRepository.class);
    private final WorkforceMapper mapper = mock(WorkforceMapper.class);
    private final IPlanningService planning = mock(IPlanningService.class);
    private final AssignmentService service = new AssignmentService(assignments, workers, mapper, planning);
    private final UUID workerId = UUID.randomUUID();
    private final UUID taskId = UUID.randomUUID();
    private final AssignmentRequest request = new AssignmentRequest(
            workerId, taskId, LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-05"));

    @BeforeEach
    void workerExists() {
        when(workers.existsById(workerId)).thenReturn(true);
    }

    @Test
    void rejectsDoneTaskWithoutSavingAssignment() {
        when(planning.findTask(taskId)).thenReturn(Optional.of(new TaskDto(taskId, UUID.randomUUID(), "DONE")));

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("tâche est terminée");

        verify(assignments, never()).save(any(Assignment.class));
    }

    @Test
    void acceptsNonDoneTask() {
        when(planning.findTask(taskId))
                .thenReturn(Optional.of(new TaskDto(taskId, UUID.randomUUID(), "IN_PROGRESS")));
        Assignment model = new Assignment(UUID.randomUUID(), workerId, taskId, request.from(), request.to());
        AssignmentResponse response = new AssignmentResponse(
                model.id(), workerId, taskId, request.from(), request.to());
        when(mapper.toModel(request)).thenReturn(model);
        when(assignments.save(model)).thenReturn(model);
        when(mapper.toResponse(model)).thenReturn(response);

        assertThat(service.create(request)).isEqualTo(response);
    }

    @Test
    void keepsLegacyBehaviorWhenPlanningIsDisabled() {
        when(planning.findTask(taskId)).thenReturn(Optional.empty());
        Assignment model = new Assignment(UUID.randomUUID(), workerId, taskId, request.from(), request.to());
        AssignmentResponse response = new AssignmentResponse(
                model.id(), workerId, taskId, request.from(), request.to());
        when(mapper.toModel(request)).thenReturn(model);
        when(assignments.save(model)).thenReturn(model);
        when(mapper.toResponse(model)).thenReturn(response);

        assertThat(service.create(request)).isEqualTo(response);
    }
}
