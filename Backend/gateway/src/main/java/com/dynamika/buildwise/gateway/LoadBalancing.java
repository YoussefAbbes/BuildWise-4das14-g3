package com.dynamika.buildwise.gateway;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.DefaultResponse;
import org.springframework.cloud.client.loadbalancer.EmptyResponse;
import org.springframework.cloud.client.loadbalancer.Request;
import org.springframework.cloud.client.loadbalancer.Response;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.filter.ReactiveLoadBalancerClientFilter;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClients;
import org.springframework.cloud.loadbalancer.core.ReactorLoadBalancer;
import org.springframework.cloud.loadbalancer.core.ReactorServiceInstanceLoadBalancer;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Répartition de charge des routes lb:// : la requête va à l'instance qui en a le moins en cours.
 * Une instance dont la connexion casse est mise de côté 10 s, le temps qu'Eureka la retire.
 */
@Component
@LoadBalancerClients(defaultConfiguration = PerService.class)
public class LoadBalancing implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(LoadBalancing.class);
    private static final long ASIDE_NANOS = 10_000_000_000L;

    private final Map<String, AtomicInteger> running = new ConcurrentHashMap<>();
    private final Map<String, Long> brokenAt = new ConcurrentHashMap<>();
    private final AtomicInteger turn = new AtomicInteger();

    /** À charge égale, chacune son tour. */
    Response<ServiceInstance> pick(List<ServiceInstance> all) {
        if (all.isEmpty()) {
            return new EmptyResponse();
        }
        List<ServiceInstance> usable = all.stream().filter(i -> !aside(key(i))).toList();
        if (usable.isEmpty()) {
            usable = all;
        }
        int first = turn.getAndIncrement() & Integer.MAX_VALUE;
        ServiceInstance best = null;
        for (int n = 0; n < usable.size(); n++) {
            ServiceInstance candidate = usable.get((first % usable.size() + n) % usable.size());
            if (best == null || load(candidate) < load(best)) {
                best = candidate;
            }
        }
        return new DefaultResponse(best);
    }

    // Juste après le choix de l'instance. doFinally compte aussi les requêtes abandonnées par le client.
    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        Response<ServiceInstance> chosen = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_LOADBALANCER_RESPONSE_ATTR);
        if (chosen == null || !chosen.hasServer()) {
            return chain.filter(exchange);
        }
        String key = key(chosen.getServer());
        AtomicInteger count = running.computeIfAbsent(key, k -> new AtomicInteger());
        return Mono.defer(() -> {
            int now = count.incrementAndGet();
            log.debug("{} {} -> {} ({} en cours)", exchange.getRequest().getMethod(),
                    exchange.getRequest().getPath(), key, now);
            return chain.filter(exchange)
                    .doOnError(IOException.class, e -> brokenAt.put(key, System.nanoTime()))
                    .doFinally(end -> count.decrementAndGet());
        });
    }

    @Override
    public int getOrder() {
        return ReactiveLoadBalancerClientFilter.LOAD_BALANCER_CLIENT_FILTER_ORDER + 1;
    }

    private int load(ServiceInstance instance) {
        AtomicInteger count = running.get(key(instance));
        return count == null ? 0 : count.get();
    }

    private boolean aside(String key) {
        Long since = brokenAt.get(key);
        return since != null && System.nanoTime() - since < ASIDE_NANOS;
    }

    private static String key(ServiceInstance instance) {
        return instance.getServiceId() + " " + instance.getHost() + ":" + instance.getPort();
    }
}

/** Créé une fois par service, dans son propre contexte : ni @Configuration, ni imbriqué dans LoadBalancing. */
class PerService {
    @Bean
    ReactorLoadBalancer<ServiceInstance> leastBusy(ServiceInstanceListSupplier instances, LoadBalancing balancing) {
        return new ReactorServiceInstanceLoadBalancer() {
            @Override
            public Mono<Response<ServiceInstance>> choose(Request request) {
                return instances.get(request).next().map(balancing::pick);
            }
        };
    }
}
