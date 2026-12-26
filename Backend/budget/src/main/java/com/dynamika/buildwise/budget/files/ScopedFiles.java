package com.dynamika.buildwise.budget.files;

import com.dynamika.buildwise.budget.client.CompanyScope;
import com.dynamika.buildwise.budget.exception.NotFoundException;
import com.dynamika.buildwise.budget.service.IBudgetLineService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.handler.MappedInterceptor;

// Les factures suivent leur ligne de budget : pour un appelant limité à son entreprise (CompanyScope), 404 si la
// ligne n'est pas sur l'un de ses chantiers. FileController n'est pas touché.
@Configuration
public class ScopedFiles {
    @Bean
    MappedInterceptor filesFollowTheirLine(CompanyScope scope, IBudgetLineService lines) {
        return new MappedInterceptor(new String[] {"/budget-lines/*/invoices/**"}, new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                if (scope.restricted()
                        && request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) instanceof Map<?, ?> path) {
                    lines.findById(parse(String.valueOf(path.get("lineId"))));
                }
                return true;
            }
        });
    }

    private static UUID parse(String lineId) {
        try {
            return UUID.fromString(lineId);
        } catch (IllegalArgumentException e) {
            throw new NotFoundException("ligne de budget introuvable : " + lineId);
        }
    }
}
