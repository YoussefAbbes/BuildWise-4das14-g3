package com.dynamika.buildwise.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dynamika.buildwise.notification.model.Notification;
import com.dynamika.buildwise.notification.repository.NotificationRepository;
import com.dynamika.buildwise.notification.service.NotificationService;
import com.mongodb.client.MongoClient;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.StreamSupport;
import org.bson.UuidRepresentation;
import org.bson.codecs.UuidCodec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.mongodb.core.index.IndexDefinition;
import org.springframework.data.mongodb.core.index.IndexResolver;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

// Repository et Redis simulés : aucun conteneur nécessaire.
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NotificationApplicationTests {

    static final UUID U1 = UUID.fromString("10000000-0000-0000-0000-000000000002");
    static final UUID N1 = UUID.fromString("b0000000-0000-0000-0000-000000000001");
    static final UUID N2 = UUID.fromString("b0000000-0000-0000-0000-000000000002");
    static final Instant AT = Instant.parse("2026-12-01T10:00:00Z");
    static final String KEY = NotificationService.counterKey(U1);

    @Autowired MockMvc mvc;
    @Autowired MongoClient mongoClient;
    @Autowired MongoMappingContext mappingContext;
    @MockitoBean NotificationRepository repo;
    @MockitoBean StringRedisTemplate redis;
    @MockitoBean ValueOperations<String, String> ops;

    @BeforeEach
    void redisOps() {
        when(redis.opsForValue()).thenReturn(ops);
    }

    static Notification n(UUID id, boolean read) {
        return new Notification(id, U1, "TASK_BLOCKED", "Tâche bloquée", "béton en retard", read, null, AT);
    }

    @Test
    void servesOpenApi() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/notifications']").exists())
                .andExpect(jsonPath("$.paths['/notifications/unread-count']").exists())
                .andExpect(jsonPath("$.paths['/notifications/{id}/read']").exists())
                .andExpect(jsonPath("$.paths['/notifications/read-all']").exists());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }

    // Création : non lu, id et date posés par le mapper, la clé du compteur est effacée.
    @Test
    void createStoresUnreadAndClearsTheCounter() throws Exception {
        when(repo.save(any())).then(returnsFirstArg());
        mvc.perform(post("/notifications").contentType(MediaType.APPLICATION_JSON).content(
                        "{\"userId\":\"" + U1 + "\",\"type\":\"LOW_STOCK\",\"title\":\"Stock faible\",\"message\":\"12 sacs\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.userId").value(U1.toString()))
                .andExpect(jsonPath("$.read").value(false))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
        verify(redis).delete(KEY);

        mvc.perform(post("/notifications").contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.userId").exists())
                .andExpect(jsonPath("$.errors.type").exists())
                .andExpect(jsonPath("$.errors.title").exists());
    }

    @Test
    void inboxAllOrUnreadOnly() throws Exception {
        when(repo.findByUserIdOrderByCreatedAtDesc(U1)).thenReturn(List.of(n(N1, false), n(N2, true)));
        when(repo.findByUserIdAndReadFalseOrderByCreatedAtDesc(U1)).thenReturn(List.of(n(N1, false)));
        mvc.perform(get("/notifications").param("userId", U1.toString())).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[1].read").value(true));
        mvc.perform(get("/notifications").param("userId", U1.toString()).param("unread", "true")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(N1.toString()));
        mvc.perform(get("/notifications")).andExpect(status().isBadRequest());
    }

    // Clé présente : Redis répond seul. Clé absente : MongoDB compte, Redis garde le nombre 10 min.
    @Test
    void unreadCountFromRedisThenFromMongo() throws Exception {
        when(ops.get(KEY)).thenReturn("7");
        mvc.perform(get("/notifications/unread-count").param("userId", U1.toString())).andExpect(status().isOk())
                .andExpect(jsonPath("$.unread").value(7));
        verify(repo, never()).countByUserIdAndReadFalse(any());

        when(ops.get(KEY)).thenReturn(null);
        when(repo.countByUserIdAndReadFalse(U1)).thenReturn(3L);
        mvc.perform(get("/notifications/unread-count").param("userId", U1.toString())).andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(U1.toString())).andExpect(jsonPath("$.unread").value(3));
        verify(ops).set(KEY, "3", Duration.ofMinutes(10));
    }

    // Redis éteint : la cloche répond quand même (compte MongoDB), créer et lire marchent aussi.
    @Test
    void redisDownFallsBackToMongo() throws Exception {
        when(ops.get(anyString())).thenThrow(new RedisConnectionFailureException("down"));
        when(redis.delete(anyString())).thenThrow(new RedisConnectionFailureException("down"));
        when(repo.countByUserIdAndReadFalse(U1)).thenReturn(2L);
        mvc.perform(get("/notifications/unread-count").param("userId", U1.toString())).andExpect(status().isOk())
                .andExpect(jsonPath("$.unread").value(2));

        when(repo.findById(N1)).thenReturn(Optional.of(n(N1, false)));
        when(repo.save(any())).then(returnsFirstArg());
        mvc.perform(patch("/notifications/" + N1 + "/read")).andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true));
    }

    @Test
    void markReadOnceAnd404() throws Exception {
        when(repo.findById(N1)).thenReturn(Optional.of(n(N1, false)));
        when(repo.findById(N2)).thenReturn(Optional.of(n(N2, true)));
        when(repo.save(any())).then(returnsFirstArg());

        mvc.perform(patch("/notifications/" + N1 + "/read")).andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true)).andExpect(jsonPath("$.title").value("Tâche bloquée"));
        verify(repo).save(n(N1, true));
        verify(redis).delete(KEY);

        // déjà lu : rien n'est réécrit
        mvc.perform(patch("/notifications/" + N2 + "/read")).andExpect(status().isOk());
        verify(repo, never()).save(n(N2, true));

        UUID unknown = UUID.fromString("b0000000-0000-0000-0000-0000000000ff");
        mvc.perform(patch("/notifications/" + unknown + "/read")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("notification introuvable : " + unknown));
    }

    @Test
    @SuppressWarnings("unchecked")
    void markAllRead() throws Exception {
        when(repo.findByUserIdAndReadFalseOrderByCreatedAtDesc(U1)).thenReturn(List.of(n(N1, false), n(N2, false)), List.of());
        mvc.perform(patch("/notifications/read-all").param("userId", U1.toString())).andExpect(status().isOk())
                .andExpect(jsonPath("$.updated").value(2));
        ArgumentCaptor<List<Notification>> saved = ArgumentCaptor.forClass(List.class);
        verify(repo).saveAll(saved.capture());
        assertThat(saved.getValue()).allMatch(Notification::read).hasSize(2);
        verify(redis).delete(KEY);

        mvc.perform(patch("/notifications/read-all").param("userId", U1.toString())).andExpect(status().isOk())
                .andExpect(jsonPath("$.updated").value(0));
        verify(repo).saveAll(anyList());
    }

    // UUID en binaire standard ; index TTL de 90 jours et index de la boîte de réception déclarés.
    @Test
    void mongoSettingsAndIndexes() {
        UuidCodec uuidCodec = (UuidCodec) mongoClient.getDatabase("notification_db").getCodecRegistry().get(UUID.class);
        assertThat(uuidCodec.getUuidRepresentation()).isEqualTo(UuidRepresentation.STANDARD);

        List<org.bson.Document> indexes = StreamSupport.stream(
                        IndexResolver.create(mappingContext).resolveIndexFor(Notification.class).spliterator(), false)
                .map(IndexDefinition::getIndexOptions).toList();
        assertThat(indexes).anySatisfy(o -> {
            assertThat(o.get("name")).isEqualTo("ttl_90_days");
            assertThat(o.get("expireAfterSeconds")).isEqualTo(90L * 24 * 3600);
        });
        assertThat(indexes).anySatisfy(o -> assertThat(o.get("name")).isEqualTo("user_inbox"));
    }
}
