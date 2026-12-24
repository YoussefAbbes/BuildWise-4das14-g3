package com.dynamika.buildwise.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.dynamika.buildwise.search.enums.SearchType;
import com.dynamika.buildwise.search.model.MaterialDoc;
import com.dynamika.buildwise.search.model.ProjectDoc;
import com.dynamika.buildwise.search.security.RoleRules;
import com.dynamika.buildwise.search.service.ScopedSearchService;
import com.dynamika.buildwise.search.service.SearchService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class SearchSecurityTests {
    private static final String COMPANY_ID = "c0000000-0000-0000-0000-000000000001";

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void siteManagerCanReadProjectsButNotAlerts() {
        authenticate(List.of("SITE_MANAGER"), COMPANY_ID);

        RoleRules.check(SearchType.PROJECTS);
        assertThrows(AccessDeniedException.class, () -> RoleRules.check(SearchType.ALERTS));
    }

    @Test
    void administrativeRoleIsNotGrantedIndexAccess() {
        authenticate(List.of("ADMIN"), COMPANY_ID);

        AccessDeniedException denied = assertThrows(AccessDeniedException.class,
                () -> RoleRules.check(SearchType.PROJECTS));
        assertEquals("Le rôle Administrateur ne peut pas consulter les chantiers.", denied.getMessage());
    }

    @Test
    void projectLookupUsesCompanyScopedMeilisearchQuery() {
        SearchService delegate = mock(SearchService.class);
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
        SearchService delegate = mock(SearchService.class);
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
    void cannotWriteAProjectForAnotherCompany() {
        SearchService delegate = mock(SearchService.class);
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
