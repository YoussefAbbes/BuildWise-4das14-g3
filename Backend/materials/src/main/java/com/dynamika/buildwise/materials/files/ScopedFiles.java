package com.dynamika.buildwise.materials.files;

import com.dynamika.buildwise.materials.client.CompanyScope;
import com.dynamika.buildwise.materials.exception.NotFoundException;
import com.dynamika.buildwise.materials.service.IMaterialOrderService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.handler.MappedInterceptor;

// Les bons de livraison suivent leur commande : pour un appelant limité à son entreprise (CompanyScope), 404 si la
// commande n'est pas sur l'un de ses chantiers. FileController n'est pas touché.
@Configuration
public class ScopedFiles {
    @Bean
    MappedInterceptor filesFollowTheirOrder(CompanyScope scope, IMaterialOrderService orders) {
        return new MappedInterceptor(new String[] {"/material-orders/*/delivery-notes/**"}, new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                if (scope.restricted()
                        && request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) instanceof Map<?, ?> path) {
                    orders.findById(parse(String.valueOf(path.get("orderId"))));
                }
                return true;
            }
        });
    }

    private static UUID parse(String orderId) {
        try {
            return UUID.fromString(orderId);
        } catch (IllegalArgumentException e) {
            throw new NotFoundException("commande introuvable : " + orderId);
        }
    }
}
