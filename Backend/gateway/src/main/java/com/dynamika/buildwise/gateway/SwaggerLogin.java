package com.dynamika.buildwise.gateway;

import java.util.Map;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.filter.NettyWriteResponseFilter;
import org.springframework.cloud.gateway.filter.factory.rewrite.ModifyResponseBodyGatewayFilterFactory;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Dans les descriptions /docs/<service>, le jeton à coller devient une connexion : « Authorize » envoie
 * l'e-mail et le mot de passe à Keycloak, par la route /realms/**, et garde le jeton reçu.
 */
@Component
public class SwaggerLogin implements GlobalFilter, Ordered {
    private static final Map<String, Object> LOGIN = Map.of("type", "oauth2",
            "description", "E-mail et mot de passe de votre compte BuildWise. Laisser client_secret vide.",
            "flows", Map.of("password", Map.of(
                    "tokenUrl", "/realms/buildwise/protocol/openid-connect/token", "scopes", Map.of())));

    private final GatewayFilter rewrite;

    public SwaggerLogin(ModifyResponseBodyGatewayFilterFactory factory) {
        this.rewrite = factory.apply(new ModifyResponseBodyGatewayFilterFactory.Config()
                .setRewriteFunction(Map.class, Map.class, (exchange, docs) -> Mono.justOrEmpty(withLogin(docs))));
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return exchange.getRequest().getPath().value().startsWith("/docs/")
                ? rewrite.filter(exchange, chain) : chain.filter(exchange);
    }

    // Avant l'écriture de la réponse, sinon elle est déjà partie.
    @Override
    public int getOrder() {
        return NettyWriteResponseFilter.WRITE_RESPONSE_FILTER_ORDER - 1;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> withLogin(Map<String, Object> docs) {
        if (docs != null && docs.get("components") instanceof Map<?, ?> c
                && c.get("securitySchemes") instanceof Map<?, ?> schemes && schemes.containsKey("bearer")) {
            ((Map<String, Object>) schemes).put("bearer", LOGIN);
        }
        return docs;
    }
}
