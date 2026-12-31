package com.dynamika.buildwise.search.config;

import com.dynamika.buildwise.search.enums.SearchType;
import com.dynamika.buildwise.search.security.RoleRules;
import java.util.Optional;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;

@Configuration
public class CompanyFilterConfig {
    public static boolean isScoped(SearchType type) {
        return type != SearchType.MATERIALS;   // le catalogue est commun à toutes les entreprises
    }

    /** Vide : aucune limite (sans jeton, ou super administrateur). */
    public static Optional<String> currentCompanyId() {
        return RoleRules.token().filter(jwt -> !RoleRules.isSuperAdmin(jwt)).map(jwt -> {
            String companyId = jwt.getClaimAsString("companyId");
            if (companyId == null || companyId.isBlank()) {
                throw new AccessDeniedException("Le jeton ne contient pas de companyId.");
            }
            return companyId;
        });
    }

    public static Optional<String> filterFor(SearchType type) {
        if (!isScoped(type)) {
            return Optional.empty();
        }
        return currentCompanyId().map(CompanyFilterConfig::companyFilter);
    }

    public static Optional<String> filterFor(SearchType type, String companyId) {
        return isScoped(type) ? Optional.of(companyFilter(companyId)) : Optional.empty();
    }

    private static String companyFilter(String companyId) {
        return "companyId = \"" + companyId.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    public static void requireOwnership(SearchType type, String documentCompanyId) {
        if (!isScoped(type) || currentCompanyId().isEmpty()) {
            return;
        }
        currentCompanyId().filter(companyId -> companyId.equals(documentCompanyId)).orElseThrow(
                () -> new org.springframework.security.access.AccessDeniedException("Accès refusé."));
    }
}
