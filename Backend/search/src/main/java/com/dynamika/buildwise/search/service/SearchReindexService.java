package com.dynamika.buildwise.search.service;

import com.dynamika.buildwise.search.enums.SearchType;
import com.dynamika.buildwise.search.model.BudgetDoc;
import com.dynamika.buildwise.search.model.MaterialDoc;
import com.dynamika.buildwise.search.model.ProjectDoc;
import com.dynamika.buildwise.search.model.TaskDoc;
import com.dynamika.buildwise.search.model.WorkerDoc;
import com.dynamika.buildwise.search.security.RoleRules;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

@Service
public class SearchReindexService {
    private static final ParameterizedTypeReference<List<ProjectSnapshot>> PROJECTS =
            new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<List<WorkerSnapshot>> WORKERS =
            new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<List<MaterialSnapshot>> MATERIALS =
            new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<List<WorkerScoreSnapshot>> SCORES =
            new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<List<TaskSnapshot>> TASKS =
            new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<List<BudgetLineSnapshot>> BUDGET_LINES =
            new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<List<BudgetCostSnapshot>> BUDGET_COSTS =
            new ParameterizedTypeReference<>() {};

    private final RestClient restClient;
    private final ISearchService search;
    private final String planningUrl;
    private final String workforceUrl;
    private final String materialsUrl;
    private final String evaluationUrl;
    private final String budgetUrl;

    public SearchReindexService(
            ISearchService search,
            @Value("${buildwise.reindex.planning-url}") String planningUrl,
            @Value("${buildwise.reindex.workforce-url}") String workforceUrl,
            @Value("${buildwise.reindex.materials-url}") String materialsUrl,
            @Value("${buildwise.reindex.evaluation-url}") String evaluationUrl,
            @Value("${buildwise.reindex.budget-url}") String budgetUrl) {
        this.restClient = RestClient.create();
        this.search = search;
        this.planningUrl = planningUrl;
        this.workforceUrl = workforceUrl;
        this.materialsUrl = materialsUrl;
        this.evaluationUrl = evaluationUrl;
        this.budgetUrl = budgetUrl;
    }

    public ReindexResult reindex() {
        Jwt caller = RoleRules.token().orElseThrow(
                () -> new ResponseStatusException(UNAUTHORIZED, "Une session authentifiée est nécessaire."));
        RoleRules.check(SearchType.PROJECTS);
        RoleRules.check(SearchType.WORKERS);
        RoleRules.check(SearchType.MATERIALS);
        RoleRules.check(SearchType.TASKS);
        RoleRules.check(SearchType.BUDGETS);

        List<ProjectSnapshot> projects = get(planningUrl + "/projects", caller, PROJECTS);
        List<WorkerSnapshot> workers = get(workforceUrl + "/workers", caller, WORKERS);
        List<MaterialSnapshot> materials = get(materialsUrl + "/materials", caller, MATERIALS);
        List<WorkerScoreSnapshot> scores = get(evaluationUrl + "/scores", caller, SCORES);
        List<TaskSnapshot> tasks = get(planningUrl + "/tasks", caller, TASKS);

        Map<UUID, ProjectSnapshot> projectsById = projects.stream()
                .collect(Collectors.toMap(ProjectSnapshot::id, Function.identity()));
        Map<UUID, BudgetLineSnapshot> linesById = new LinkedHashMap<>();
        Map<UUID, List<BudgetCostSnapshot>> costsByProject = new LinkedHashMap<>();
        for (ProjectSnapshot project : projects) {
            List<BudgetLineSnapshot> lines = get(
                    budgetUrl + "/budget-lines?projectId=" + project.id(), caller, BUDGET_LINES);
            lines.forEach(line -> linesById.put(line.id(), line));
            costsByProject.put(project.id(), get(
                    budgetUrl + "/projects/" + project.id() + "/costs", caller, BUDGET_COSTS));
        }

        String companyId = caller.getClaimAsString("companyId");
        if (companyId == null || companyId.isBlank()) {
            throw new ResponseStatusException(UNAUTHORIZED, "Le jeton ne contient pas de companyId.");
        }
        // un super administrateur lit toutes les entreprises : chacune est effacée puis réécrite
        Set<UUID> companies = new HashSet<>(Set.of(UUID.fromString(companyId)));
        projects.forEach(project -> companies.add(project.companyId()));
        workers.forEach(worker -> companies.add(worker.companyId()));
        for (SearchType scopedType : List.of(SearchType.PROJECTS, SearchType.WORKERS,
                SearchType.TASKS, SearchType.BUDGETS)) {
            companies.forEach(company -> search.deleteByField(scopedType, "companyId", company));
        }
        projects.forEach(project -> search.save(SearchType.PROJECTS,
                new ProjectDoc(project.id(), project.companyId().toString(), project.name(), project.status())));
        workers.forEach(worker -> search.save(SearchType.WORKERS,
                new WorkerDoc(worker.id(), worker.companyId().toString(), worker.fullName(),
                        worker.skills().stream().sorted().toList(), null)));
        materials.forEach(material -> search.save(SearchType.MATERIALS,
                new MaterialDoc(material.id(), material.name())));
        tasks.stream().filter(task -> projectsById.containsKey(task.projectId())).forEach(task -> {
            ProjectSnapshot project = projectsById.get(task.projectId());
            search.save(SearchType.TASKS, new TaskDoc(task.id(), project.companyId().toString(), task.projectId(),
                    project.name(), task.name(), task.status(), task.requiredSkill(), task.plannedEnd(), task.progress()));
        });

        Map<UUID, Boolean> indexedWorkers = workers.stream()
                .collect(Collectors.toMap(WorkerSnapshot::id, worker -> true));
        int indexedScores = 0;
        for (WorkerScoreSnapshot score : scores) {
            if (indexedWorkers.containsKey(score.workerId())) {
                Map<String, Object> fields = new LinkedHashMap<>();
                fields.put("id", score.workerId());
                fields.put("score", score.average());
                search.update(SearchType.WORKERS, fields);
                indexedScores++;
            }
        }

        for (BudgetLineSnapshot line : linesById.values()) {
            ProjectSnapshot project = projectsById.get(line.projectId());
            if (project == null) {
                continue;
            }
            search.save(SearchType.BUDGETS, new BudgetDoc(line.id(), project.companyId().toString(),
                    project.id(), project.name(), "BUDGET_LINE", line.category(), line.amount(), null,
                    "Budget prévu " + line.category(), null, line.id()));
        }
        int indexedCosts = 0;
        for (Map.Entry<UUID, List<BudgetCostSnapshot>> entry : costsByProject.entrySet()) {
            ProjectSnapshot project = projectsById.get(entry.getKey());
            for (BudgetCostSnapshot cost : entry.getValue()) {
                BudgetLineSnapshot line = linesById.get(cost.budgetLineId());
                if (line == null) {
                    continue;
                }
                search.save(SearchType.BUDGETS, new BudgetDoc(cost.id(), project.companyId().toString(),
                        project.id(), project.name(), "COST", line.category(), cost.amount(), cost.source(),
                        "Dépense " + line.category() + " " + cost.source(), cost.occurredAt(), line.id()));
                indexedCosts++;
            }
        }

        return new ReindexResult(projects.size(), workers.size(), materials.size(), indexedScores, tasks.size(),
                linesById.size(), indexedCosts,
                List.of("Les alertes historiques ne sont pas exposées par une API source; les nouvelles alertes "
                        + "continuent d'être indexées par RabbitMQ."));
    }

    private <T> List<T> get(String url, Jwt caller, ParameterizedTypeReference<List<T>> responseType) {
        try {
            List<T> response = restClient.get()
                    .uri(url)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + caller.getTokenValue())
                    .retrieve()
                    .body(responseType);
            if (response == null) {
                throw new IllegalStateException("Le service source a retourné une réponse vide : " + url);
            }
            return response;
        } catch (org.springframework.web.client.RestClientResponseException exception) {
            throw new ResponseStatusException(BAD_GATEWAY,
                    "Le service source a refusé la réindexation (" + exception.getStatusCode() + ") : " + url,
                    exception);
        } catch (org.springframework.web.client.ResourceAccessException exception) {
            throw new ResponseStatusException(BAD_GATEWAY,
                    "Le service source est indisponible : " + url, exception);
        }
    }

    public record ReindexResult(int projects, int workers, int materials, int workerScores, int tasks,
                                int budgetLines, int budgetCosts,
                                List<String> notImported) {}

    private record ProjectSnapshot(UUID id, UUID companyId, String name, String status) {}

    private record WorkerSnapshot(UUID id, UUID companyId, String fullName, Set<String> skills) {}

    private record MaterialSnapshot(UUID id, String name) {}

    private record WorkerScoreSnapshot(UUID workerId, String fullName, BigDecimal average, int count) {}

    private record TaskSnapshot(UUID id, UUID projectId, UUID phaseId, String name, java.time.LocalDate plannedEnd,
                                int progress, String status, String requiredSkill) {}

    private record BudgetLineSnapshot(UUID id, UUID projectId, String category, BigDecimal amount) {}

    private record BudgetCostSnapshot(UUID id, UUID budgetLineId, String source, BigDecimal amount, UUID eventId,
                                      Instant occurredAt) {}
}
