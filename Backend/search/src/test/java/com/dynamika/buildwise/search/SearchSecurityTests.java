package com.dynamika.buildwise.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.dynamika.buildwise.search.controller.SearchController;
import com.dynamika.buildwise.search.enums.AlertKind;
import com.dynamika.buildwise.search.enums.SearchType;
import com.dynamika.buildwise.search.model.BudgetDoc;
import com.dynamika.buildwise.search.model.MaterialDoc;
import com.dynamika.buildwise.search.model.ProjectDoc;
import com.dynamika.buildwise.search.security.RoleRules;
import com.dynamika.buildwise.search.service.ScopedSearchService;
import com.dynamika.buildwise.search.service.SearchEngine;
import com.dynamika.buildwise.search.service.SearchReindexService;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;

class SearchSecurityTests {
    private static final String COMPANY_ID = "c0000000-0000-0000-0000-000000000001";

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void siteManagerCanReadProjectsButNotBudgets() {
        authenticate(List.of("SITE_MANAGER"), COMPANY_ID);

        RoleRules.check(SearchType.PROJECTS);
        assertThrows(AccessDeniedException.class, () -> RoleRules.check(SearchType.BUDGETS));
    }

    @Test
    void administrativeRoleIsNotGrantedIndexAccess() {
        authenticate(List.of("ADMIN"), COMPANY_ID);

        AccessDeniedException denied = assertThrows(AccessDeniedException.class,
                () -> RoleRules.check(SearchType.PROJECTS));
        assertEquals("Le rôle Administrateur ne peut pas consulter les chantiers.", denied.getMessage());
    }

    @Test
    void superAdminSearchesEverythingInEveryCompany() {
        SearchEngine delegate = mock(SearchEngine.class);
        UUID id = UUID.randomUUID();
        ProjectDoc other = new ProjectDoc(id, "c0000000-0000-0000-0000-000000000002", "Projet", "PLANNED");
        authenticate(List.of("SUPER_ADMIN", "ADMIN"), COMPANY_ID);

        for (SearchType type : SearchType.values()) {
            RoleRules.check(type);
        }
        assertEquals(List.of(AlertKind.values()), RoleRules.readableAlerts());
        ScopedSearchService scoped = new ScopedSearchService(delegate);
        scoped.find(SearchType.PROJECTS, id);
        scoped.save(SearchType.PROJECTS, other);
        verify(delegate).find(SearchType.PROJECTS, id);
        verify(delegate).save(SearchType.PROJECTS, other);
    }

    // Chaque budget garde l'entreprise de son chantier, pas celle du super administrateur.
    @Test
    void aSuperAdminReindexKeepsEachBudgetInItsCompany() throws Exception {
        String company2 = "c0000000-0000-0000-0000-000000000002";
        String project = "d0000000-0000-0000-0000-000000000001";
        HttpServer services = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        services.createContext("/", exchange -> {
            byte[] body = (switch (exchange.getRequestURI().getPath()) {
                case "/projects" -> "[{\"id\":\"" + project + "\",\"companyId\":\"" + company2 + "\",\"name\":\"P\",\"status\":\"PLANNED\"}]";
                case "/budget-lines" -> "[{\"id\":\"" + project + "\",\"projectId\":\"" + project + "\",\"category\":\"LABOR\",\"amount\":1}]";
                default -> "[]";
            }).getBytes();
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        services.start();
        try {
            SearchEngine delegate = mock(SearchEngine.class);
            String url = "http://localhost:" + services.getAddress().getPort();
            authenticate(List.of("SUPER_ADMIN", "ADMIN"), COMPANY_ID);
            new SearchReindexService(new ScopedSearchService(delegate), url, url, url, url, url).reindex();

            ArgumentCaptor<BudgetDoc> saved = ArgumentCaptor.forClass(BudgetDoc.class);
            verify(delegate).save(eq(SearchType.BUDGETS), saved.capture());
            assertEquals(company2, saved.getValue().companyId());
            verify(delegate).deleteByField(SearchType.BUDGETS, "companyId", UUID.fromString(company2));
        } finally {
            services.stop(0);
        }
    }

    @Test
    void projectLookupUsesCompanyScopedElasticsearchQuery() {
        SearchEngine delegate = mock(SearchEngine.class);
        UUID id = UUID.randomUUID();
        authenticate(List.of("PROJECT_MANAGER"), COMPANY_ID);

        ScopedSearchService scoped = new ScopedSearchService(delegate);
        scoped.find(SearchType.PROJECTS, id);

        verify(delegate).find(SearchType.PROJECTS, id, COMPANY_ID);
        verify(delegate, org.mockito.Mockito.never()).find(SearchType.PROJECTS, id);
    }

    @Test
    void companyFilterUsesTheAuthenticatedCompany() {
        authenticate(List.of("PROJECT_MANAGER"), COMPANY_ID);

        assertEquals("companyId = \"" + COMPANY_ID + "\"",
                com.dynamika.buildwise.search.config.CompanyFilterConfig.filterFor(SearchType.PROJECTS).orElseThrow());
    }

    @Test
    void missingRoleIsForbiddenWithAReason() {
        authenticate(List.of(), COMPANY_ID);

        assertEquals("Votre compte n'a aucun rôle BuildWise : accès refusé.",
                assertThrows(AccessDeniedException.class, () -> RoleRules.check(SearchType.PROJECTS)).getMessage());
    }

    @Test
    void tokenWithoutCompanyIdCannotSearchCompanyScopedIndexes() {
        authenticate(List.of("PROJECT_MANAGER"), null);

        assertThrows(AccessDeniedException.class,
                () -> com.dynamika.buildwise.search.config.CompanyFilterConfig.filterFor(SearchType.PROJECTS));
    }

    @Test
    void anyAuthenticatedRoleCanWriteToSharedIndexes() {
        SearchEngine delegate = mock(SearchEngine.class);
        ScopedSearchService scoped = new ScopedSearchService(delegate);
        authenticate(List.of("PURCHASING_MANAGER"), COMPANY_ID);
        MaterialDoc material = new MaterialDoc(UUID.randomUUID(), "Ciment");
        Map<String, Object> fields = Map.of("id", UUID.randomUUID());
        UUID materialId = UUID.randomUUID();

        scoped.save(SearchType.MATERIALS, material);
        scoped.update(SearchType.WORKERS, fields);
        scoped.delete(SearchType.MATERIALS, materialId);

        verify(delegate).save(SearchType.MATERIALS, material);
        verify(delegate).update(SearchType.WORKERS, fields);
        verify(delegate).find(SearchType.MATERIALS, materialId);
        verify(delegate).delete(SearchType.MATERIALS, materialId);
    }

    @Test
    void alertsAreLimitedToTheCallersCompany() {
        SearchEngine delegate = mock(SearchEngine.class);
        UUID id = UUID.randomUUID();
        authenticate(List.of("PROJECT_MANAGER"), COMPANY_ID);

        new ScopedSearchService(delegate).find(SearchType.ALERTS, id);

        verify(delegate).find(SearchType.ALERTS, id, COMPANY_ID);
    }

    @Test
    void eachRoleFindsOnlyTheAlertsItMayRead() {
        authenticate(List.of("SITE_MANAGER"), COMPANY_ID);
        assertEquals(List.of(AlertKind.TASK_DELAY, AlertKind.MATERIAL_SHORTAGE, AlertKind.WORKER_SAFETY), RoleRules.readableAlerts());
        authenticate(List.of("PURCHASING_MANAGER"), COMPANY_ID);
        assertEquals(List.of(AlertKind.MATERIAL_SHORTAGE), RoleRules.readableAlerts());
        authenticate(List.of("EXECUTIVE"), COMPANY_ID);
        assertEquals(List.of(AlertKind.TASK_DELAY, AlertKind.BUDGET_OVERRUN, AlertKind.WORKER_SAFETY), RoleRules.readableAlerts());
    }

    // L'index se remplit par les événements : aucune adresse HTTP n'écrit ni ne supprime un document.
    @Test
    void reindexIsTheOnlyWriteEndpoint() {
        List<String> writes = java.util.Arrays.stream(SearchController.class.getDeclaredMethods())
                .map(m -> AnnotatedElementUtils.findMergedAnnotation(m, RequestMapping.class))
                .filter(r -> r != null && !List.of(r.method()).equals(List.of(RequestMethod.GET)))
                .flatMap(r -> java.util.Arrays.stream(r.path())).toList();

        assertEquals(List.of("/reindex"), writes);
    }

    @Test
    void cannotWriteAProjectForAnotherCompany() {
        SearchEngine delegate = mock(SearchEngine.class);
        ScopedSearchService scoped = new ScopedSearchService(delegate);
        authenticate(List.of("PROJECT_MANAGER"), COMPANY_ID);
        ProjectDoc otherCompanyProject = new ProjectDoc(UUID.randomUUID(),
                "c0000000-0000-0000-0000-000000000002", "Projet", "PLANNED");

        assertThrows(AccessDeniedException.class,
                () -> scoped.save(SearchType.PROJECTS, otherCompanyProject));
    }

    private static void authenticate(List<String> roles, String companyId) {
        Jwt.Builder builder = Jwt.withTokenValue("token")
                .header("alg", "none")
                .claim("realm_access", Map.of("roles", roles));
        if (companyId != null) {
            builder.claim("companyId", companyId);
        }
        Jwt jwt = builder.build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }
}
