package com.dynamika.buildwise.evaluation.client;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Recopie l'en-tête Authorization de la requête reçue sur l'appel OpenFeign : le service appelé voit le même jeton.
 * L'appel part sur un thread du disjoncteur, mais OpenFeign y recopie le contexte de la requête
 * (FeignCircuitBreakerInvocationHandler) : la requête reçue reste lisible ici.
 */
@Component
public class AuthorizationForwarder implements RequestInterceptor {
    @Override
    public void apply(RequestTemplate template) {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            String authorization = attributes.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
            if (authorization != null) {
                template.header(HttpHeaders.AUTHORIZATION, authorization);
            }
        }
    }
}
