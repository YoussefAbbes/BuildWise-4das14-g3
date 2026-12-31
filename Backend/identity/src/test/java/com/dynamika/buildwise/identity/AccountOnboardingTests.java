package com.dynamika.buildwise.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dynamika.buildwise.identity.client.KeycloakAdminClient;
import com.dynamika.buildwise.identity.client.KeycloakAuthClient;
import com.dynamika.buildwise.identity.dto.LinkResponse;
import com.dynamika.buildwise.identity.dto.PasswordChangeRequest;
import com.dynamika.buildwise.identity.dto.PasswordSetRequest;
import com.dynamika.buildwise.identity.dto.TokenResponse;
import com.dynamika.buildwise.identity.enums.Role;
import com.dynamika.buildwise.identity.events.AccessRequested;
import com.dynamika.buildwise.identity.exception.InvalidCredentialsException;
import com.dynamika.buildwise.identity.exception.KeycloakUnavailableException;
import com.jayway.jsonpath.JsonPath;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.client.HttpClientErrorException;

// Demandes d'accès et liens pour choisir son mot de passe : sécurité, événements et e-mails allumés ; Keycloak,
// RabbitMQ et le serveur d'e-mail simulés (rien ne part). Une base à elle : les compteurs ne voient que ses données.
@SpringBootTest(properties = {"buildwise.security.enabled=true", "buildwise.events.enabled=true",
        "buildwise.mail.enabled=true", "buildwise.front.url=http://front.test",
        "spring.datasource.url=jdbc:h2:mem:onboarding;MODE=MySQL"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class AccountOnboardingTests {

    static final String C1 = "c0000000-0000-0000-0000-000000000001";
    static final String U1 = "80000000-0000-0000-0000-000000000001";
    static final String K1 = "10000000-0000-0000-0000-000000000001";
    static final String PASSWORD = "Secret-1234";
    static final String DEAD_LINK = "Ce lien n'est plus valable : demandez-en un nouveau.";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean KeycloakAdminClient keycloak;
    @MockitoBean KeycloakAuthClient login;
    @MockitoBean RabbitTemplate rabbit;
    @MockitoBean JavaMailSender mail;

    @BeforeEach
    void reset() {
        jdbc.update("delete from access_request");
        when(mail.createMimeMessage()).thenAnswer(i -> new MimeMessage((Session) null));
        when(keycloak.create(any(), any(), any(), any(), any())).thenAnswer(i -> UUID.randomUUID().toString());
    }

    // --- Outils -----------------------------------------------------------------------------------------------

    static RequestPostProcessor admin() {
        return jwt().jwt(t -> t.subject(K1).claim("realm_access", Map.of("roles", List.of("ADMIN"))));
    }

    static RequestPostProcessor as(String keycloakId) {
        return jwt().jwt(t -> t.subject(keycloakId));
    }

    ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body));
    }

    static String json(ResultActions r) throws Exception {
        return r.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    static String demand(String email, String company) {
        return "{\"companyName\":\"" + company + "\",\"city\":\"Bizerte\",\"fullName\":\"Nadia Achats\",\"email\":\""
                + email + "\",\"role\":\"PURCHASING_MANAGER\",\"message\":\"Bonjour\"}";
    }

    /** Dépose une demande et rend son id. */
    String submitted(String email, String company) throws Exception {
        send(post("/auth/access-requests"), demand(email, company)).andExpect(status().isAccepted());
        return jdbc.queryForObject("select id from access_request where email = ?", String.class, email);
    }

    String statusOf(String request) {
        return jdbc.queryForObject("select status from access_request where id = ?", String.class, request);
    }

    int count(String table, String column, String value) {
        return jdbc.queryForObject("select count(*) from " + table + " where " + column + " = ?", Integer.class, value);
    }

    ResultActions accept(String request) throws Exception {
        return send(post("/registrations/requests/" + request + "/acceptance").with(admin()), "{\"role\":\"SITE_MANAGER\"}");
    }

    /** Un compte ; password null : ouvert sans mot de passe. Rend le JSON de l'utilisateur. */
    String user(String email, String contactEmail, String password) throws Exception {
        return json(send(post("/registrations").with(admin()), "{\"email\":\"" + email + "\",\"fullName\":\"Test Compte\","
                + (password == null ? "" : "\"password\":\"" + password + "\",")
                + (contactEmail == null ? "" : "\"contactEmail\":\"" + contactEmail + "\",")
                + "\"role\":\"SITE_MANAGER\",\"companyId\":\"" + C1 + "\"}").andExpect(status().isCreated()));
    }

    static String id(String json) { return JsonPath.read(json, "$.id"); }

    static String account(String json) { return JsonPath.read(json, "$.keycloakId"); }

    String newLink(String userId) throws Exception {
        return json(mvc.perform(post("/users/" + userId + "/access-link").with(admin()))
                .andExpect(status().isCreated()));
    }

    static String token(String link) { return JsonPath.read(link, "$.token"); }

    ResultActions choose(String token, String password) throws Exception {
        return send(post("/auth/password"), "{\"token\":\"" + token + "\",\"password\":\"" + password + "\"}");
    }

    ResultActions forgot(String email) throws Exception {
        return send(post("/auth/password-links"), "{\"email\":\"" + email + "\"}");
    }

    /** Les e-mails envoyés : attend le nombre voulu, puis vérifie qu'il n'en part pas d'autre. */
    List<MimeMessage> mails(int expected) {
        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mail, timeout(3000).times(expected)).send(sent.capture());
        verify(mail, after(300).times(expected)).send(any(MimeMessage.class));
        return sent.getAllValues();
    }

    static String to(MimeMessage m) throws Exception {
        assertThat(m.getAllRecipients()).hasSize(1);
        return m.getAllRecipients()[0].toString();
    }

    /** Les deux versions du message (texte, HTML), décodées. */
    static String text(jakarta.mail.Part part) throws Exception {
        if (!(part.getContent() instanceof jakarta.mail.Multipart parts)) return part.getContent().toString();
        StringBuilder all = new StringBuilder();
        for (int i = 0; i < parts.getCount(); i++) all.append(text(parts.getBodyPart(i))).append('\n');
        return all.toString();
    }

    static void assertChanged(MimeMessage m, String to) throws Exception {
        assertThat(to(m)).isEqualTo(to);
        assertThat(m.getSubject()).isEqualTo("Votre mot de passe BuildWise a changé");
        assertThat(text(m)).contains("vient d'être changé", "href=\"http://front.test/#/mot-de-passe\"", "cid:header").doesNotContain("/#/acces/");
        ByteArrayOutputStream whole = new ByteArrayOutputStream();
        m.saveChanges();
        m.writeTo(whole);
        assertThat(whole.toString(StandardCharsets.US_ASCII)).contains("Content-ID: <header>", "image/gif");
    }

    static List<Integer> together(List<Callable<Integer>> actions) throws Exception {
        CyclicBarrier start = new CyclicBarrier(actions.size());
        ExecutorService pool = Executors.newFixedThreadPool(actions.size());
        try {
            List<Future<Integer>> results = actions.stream().map(a -> pool.submit(() -> {
                start.await();
                return a.call();
            })).toList();
            List<Integer> statuses = new java.util.ArrayList<>();
            for (Future<Integer> r : results) statuses.add(r.get());
            return statuses.stream().sorted().toList();
        } finally {
            pool.shutdownNow();
        }
    }

    // --- Demander un accès ------------------------------------------------------------------------------------

    @Test
    void theAnswerNeverTellsWhetherTheEmailIsKnown() throws Exception {
        for (String email : List.of("nouvelle@example.com", "nouvelle@example.com", "NOUVELLE@Example.com",
                "admin@buildwise.tn")) {
            send(post("/auth/access-requests"), demand(email, "Carthage Travaux")).andExpect(status().isAccepted())
                    .andExpect(content().string("{}"));
        }
        assertThat(count("access_request", "pending_email", "nouvelle@example.com")).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from access_request", Integer.class)).isEqualTo(2);
    }

    @Test
    void theSameRequestSentTwiceAtOnceIsStoredOnce() throws Exception {
        Callable<Integer> one = () -> send(post("/auth/access-requests"), demand("double@example.com", "Double SA"))
                .andReturn().getResponse().getStatus();
        assertThat(together(List.of(one, one, one, one))).containsExactly(202, 202, 202, 202);
        assertThat(count("access_request", "email", "double@example.com")).isEqualTo(1);
    }

    @Test
    void invalidRequestsAreRefusedWithTheField() throws Exception {
        String ok = demand("x@example.com", "X");
        for (String role : List.of("ADMIN", "SUPER_ADMIN", "BOSS")) {
            send(post("/auth/access-requests"), ok.replace("PURCHASING_MANAGER", role)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.role").exists());
        }
        send(post("/auth/access-requests"), ok.replace("Bonjour", "a".repeat(501))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.message").exists());
        send(post("/auth/access-requests"), "{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.companyName").exists()).andExpect(jsonPath("$.errors.city").exists())
                .andExpect(jsonPath("$.errors.fullName").exists()).andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.role").exists());
        assertThat(jdbc.queryForObject("select count(*) from access_request", Integer.class)).isZero();
        send(post("/auth/access-requests"), ok.replace("Bonjour", "a".repeat(500))).andExpect(status().isAccepted());
    }

    @Test
    void noMoreThan200RequestsWait() throws Exception {
        for (int i = 0; i < 199; i++) {
            jdbc.update("insert into access_request (id, company_name, city, full_name, email, pending_email, role, "
                    + "status, created_at) values (?, 'x', 'x', 'x', ?, ?, 'EXECUTIVE', 'PENDING', now())",
                    UUID.randomUUID().toString(), i + "@example.com", i + "@example.com");
        }
        send(post("/auth/access-requests"), demand("derniere@example.com", "X")).andExpect(status().isAccepted());
        // le même refus pour un e-mail nouveau, en attente, ou qui a un compte
        for (String email : List.of("trop@example.com", "derniere@example.com", "admin@buildwise.tn")) {
            send(post("/auth/access-requests"), demand(email, "X")).andExpect(status().isTooManyRequests())
                    .andExpect(jsonPath("$.detail").value("Trop de demandes sont en attente, réessayez plus tard."));
        }
        jdbc.update("update access_request set status = 'REFUSED' where email = '0@example.com'");
        send(post("/auth/access-requests"), demand("trop@example.com", "X")).andExpect(status().isAccepted());
    }

    @Test
    void theAdminsAreTold() throws Exception {
        String request = submitted("annonce@example.com", "Annonce SA");
        send(post("/auth/access-requests"), demand("annonce@example.com", "Annonce SA")).andExpect(status().isAccepted());

        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(rabbit, timeout(3000)).convertAndSend(eq("buildwise.events"), eq("access.requested"), event.capture(),
                any(MessagePostProcessor.class));
        AccessRequested sent = (AccessRequested) event.getValue();
        assertThat(sent.requestId()).hasToString(request);
        assertThat(sent.companyName()).isEqualTo("Annonce SA");
        assertThat(sent.fullName()).isEqualTo("Nadia Achats");
        assertThat(sent.adminIds()).containsExactlyInAnyOrder(K1, "10000000-0000-0000-0000-000000000004");
    }

    // --- Accepter, refuser ------------------------------------------------------------------------------------

    @Test
    void acceptOpensTheAccountAndSendsTheLink() throws Exception {
        String request = submitted("accepte@example.com", "Accepte SA");
        mvc.perform(get("/registrations/requests").param("status", "PENDING").with(admin())).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(request))
                .andExpect(jsonPath("$[0].companyId").isEmpty()).andExpect(jsonPath("$[0].role").value("PURCHASING_MANAGER"))
                .andExpect(jsonPath("$[0].message").value("Bonjour")).andExpect(jsonPath("$[0].decidedAt").isEmpty());

        String done = json(accept(request).andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.email").value("accepte@example.com"))
                .andExpect(jsonPath("$.user.role").value("SITE_MANAGER"))
                .andExpect(jsonPath("$.link.sent").value(true))
                .andExpect(jsonPath("$.link.sentTo").value("accepte@example.com")));
        String companyId = JsonPath.read(done, "$.user.companyId");
        assertThat(jdbc.queryForObject("select name || '/' || city from company where id = ?", String.class, companyId))
                .isEqualTo("Accepte SA/Bizerte");
        ArgumentCaptor<String> password = ArgumentCaptor.forClass(String.class);
        verify(keycloak).create(eq("accepte@example.com"), eq("Nadia Achats"), password.capture(), eq(Role.SITE_MANAGER),
                eq(UUID.fromString(companyId)));
        assertThat(password.getValue()).hasSize(43);
        verify(rabbit, timeout(3000)).convertAndSend(any(), eq("user.registered"), any(Object.class),
                any(MessagePostProcessor.class));

        String token = JsonPath.read(done, "$.link.token");
        assertThat(token).matches("[A-Za-z0-9_-]{43}");
        assertThat(Duration.between(Instant.now(), Instant.parse(JsonPath.read(done, "$.link.expiresAt"))))
                .isBetween(Duration.ofHours(71), Duration.ofHours(72));
        MimeMessage sent = mails(1).get(0);
        assertThat(to(sent)).isEqualTo("accepte@example.com");
        assertThat(text(sent)).contains("http://front.test/#/acces/" + token, "72 heures", "Nadia Achats", "ignorez");

        mvc.perform(get("/registrations/requests").with(admin())).andExpect(jsonPath("$[0].status").value("ACCEPTED"))
                .andExpect(jsonPath("$[0].companyId").value(companyId)).andExpect(jsonPath("$[0].decidedAt").isNotEmpty());
        accept(request).andExpect(status().isConflict());
        mvc.perform(post("/registrations/requests/" + request + "/refusal").with(admin())).andExpect(status().isConflict());

        // même nom, autres majuscules : la même entreprise
        String second = submitted("collegue@example.com", "ACCEPTE sa");
        accept(second).andExpect(status().isCreated()).andExpect(header().string("Location", startsWith("/users/"))).andExpect(jsonPath("$.user.companyId").value(companyId));
        // une entreprise choisie par l'administrateur, ou inconnue
        String third = submitted("autre@example.com", "Nom Mal Tapé");
        String url = "/registrations/requests/" + third + "/acceptance";
        send(post(url).with(admin()), "{\"role\":\"EXECUTIVE\",\"companyId\":\"" + U1 + "\"}").andExpect(status().isNotFound());
        send(post(url).with(admin()), "{}").andExpect(status().isBadRequest());
        send(post(url).with(admin()), "{\"role\":\"EXECUTIVE\",\"companyId\":\"" + C1 + "\"}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.user.companyId").value(C1));
        assertThat(count("company", "name", "Nom Mal Tapé")).isZero();
    }

    @Test
    void aFailedAcceptLeavesNothingBehind() throws Exception {
        String request = submitted("echec@example.com", "Echec SA");
        // Keycloak éteint : aucun compte à supprimer
        when(keycloak.create(any(), any(), any(), any(), any())).thenThrow(new KeycloakUnavailableException("éteint"));
        accept(request).andExpect(status().isServiceUnavailable());
        verify(keycloak, never()).undoCreate(any(), any());

        // la base refuse le profil (compte déjà pris) : le compte Keycloak créé est supprimé
        org.mockito.Mockito.doReturn(K1).when(keycloak).create(any(), any(), any(), any(), any());
        accept(request).andExpect(status().isConflict());
        verify(keycloak).undoCreate(eq(K1), any());

        assertThat(statusOf(request)).isEqualTo("PENDING");
        assertThat(count("company", "name", "Echec SA")).isZero();
        assertThat(count("user_profile", "email", "echec@example.com")).isZero();
        assertThat(count("access_request", "pending_email", "echec@example.com")).isEqualTo(1);
        mails(0);

        org.mockito.Mockito.doReturn(UUID.randomUUID().toString()).when(keycloak).create(any(), any(), any(), any(), any());
        accept(request).andExpect(status().isCreated());
    }

    @Test
    void anEmailThatAlreadyHasAnAccountCannotBeAccepted() throws Exception {
        String request = submitted("admin@buildwise.tn", "Déjà SA");
        accept(request).andExpect(status().isConflict());
        verify(keycloak, never()).create(any(), any(), any(), any(), any());
        assertThat(statusOf(request)).isEqualTo("PENDING");
        accept(UUID.randomUUID().toString()).andExpect(status().isNotFound());
    }

    @Test
    void twoAdminsAcceptingAtOnceOpenOneAccount() throws Exception {
        String request = submitted("ensemble@example.com", "Ensemble SA");
        when(keycloak.create(any(), any(), any(), any(), any())).thenAnswer(i -> {
            Thread.sleep(200);   // le temps que l'autre arrive
            return UUID.randomUUID().toString();
        });
        Callable<Integer> one = () -> accept(request).andReturn().getResponse().getStatus();
        assertThat(together(List.of(one, one))).containsExactly(201, 409);
        verify(keycloak, times(1)).create(any(), any(), any(), any(), any());
    }

    @Test
    void refusePolitelyWithoutRepeatingTheRequest() throws Exception {
        String request = submitted("refus@example.com", "Achetez mes montres");
        mvc.perform(post("/registrations/requests/" + request + "/refusal").with(admin())).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUSED")).andExpect(jsonPath("$.decidedAt").isNotEmpty());
        MimeMessage sent = mails(1).get(0);
        assertThat(to(sent)).isEqualTo("refus@example.com");
        assertThat(text(sent)).contains("BuildWise").doesNotContain("montres", "Nadia", "/#/acces/");
        mvc.perform(post("/registrations/requests/" + request + "/refusal").with(admin())).andExpect(status().isConflict());

        // après un refus, la personne peut redemander ; vers un domaine interne, rien ne part
        send(post("/auth/access-requests"), demand("refus@example.com", "X")).andExpect(status().isAccepted());
        assertThat(count("access_request", "email", "refus@example.com")).isEqualTo(2);
        String internal = submitted("inconnu@buildwise.tn", "X");
        mvc.perform(post("/registrations/requests/" + internal + "/refusal").with(admin())).andExpect(status().isOk());
        mails(1);
    }

    // --- Utiliser un lien -------------------------------------------------------------------------------------

    @Test
    void aLinkWorksOnce(CapturedOutput output) throws Exception {
        String user = user("lien@example.com", null, null);
        String link = newLink(id(user));
        String token = token(link);
        assertThat(count("user_profile", "link_hash", token)).isZero();   // la base n'a que l'empreinte
        assertThat(jdbc.queryForObject("select link_hash from user_profile where id = ?", String.class, id(user)))
                .matches("[0-9a-f]{64}");
        mvc.perform(get("/auth/password-links/" + token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Test Compte")).andExpect(jsonPath("$.email").value("lien@example.com"))
                .andExpect(jsonPath("$.purpose").value("WELCOME"))
                .andExpect(jsonPath("$.expiresAt").value(JsonPath.<String>read(link, "$.expiresAt")));

        choose(token, "court").andExpect(status().isBadRequest());
        verify(keycloak, never()).setPassword(any(), any());
        doThrow(HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "", HttpHeaders.EMPTY, new byte[0], null))
                .doNothing().when(keycloak).setPassword(any(), any());
        choose(token, PASSWORD).andExpect(status().isBadRequest());   // refusé par Keycloak : le lien marche encore
        choose(token, PASSWORD).andExpect(status().isNoContent());
        verify(keycloak, times(2)).setPassword(account(user), PASSWORD);
        verify(keycloak).closeSessions(account(user));
        mails(1);   // le lien seulement : un premier mot de passe n'est pas un changement

        // utilisé, inconnu, expiré : la même réponse
        String expired = token(newLink(id(user)));
        jdbc.update("update user_profile set link_expires_at = ? where id = ?",
                Timestamp.from(Instant.now().minusSeconds(86400)), id(user));
        for (String dead : List.of(token, "inconnu", expired)) {
            choose(dead, PASSWORD).andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value(DEAD_LINK));
            mvc.perform(get("/auth/password-links/" + dead)).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value(DEAD_LINK));
        }
        verify(keycloak, times(2)).setPassword(any(), any());
        assertThat(output).doesNotContain(token, expired, PASSWORD);
    }

    @Test
    void oneLinkUsedTwiceAtOnceHasOneWinner() throws Exception {
        String token = token(newLink(id(user("course@example.com", null, null))));
        doAnswer(i -> {
            Thread.sleep(200);   // le temps que l'autre arrive
            return null;
        }).when(keycloak).setPassword(any(), any());
        Callable<Integer> one = () -> choose(token, PASSWORD).andReturn().getResponse().getStatus();
        assertThat(together(List.of(one, one, one))).containsExactly(204, 404, 404);
        verify(keycloak, times(1)).setPassword(any(), any());
    }

    // Modifier le profil pendant que le lien sert ne le remet pas en service (DynamicUpdate sur UserProfile).
    @Test
    void anEditDuringTheUseDoesNotReviveTheLink() throws Exception {
        String user = user("croise@example.com", null, null);
        String token = token(newLink(id(user)));
        doAnswer(i -> {   // appelé au milieu de PUT /users/{id}, le profil déjà chargé
            // dans un autre fil : une vraie autre requête, avec sa propre transaction
            assertThat(together(List.of(() -> choose(token, PASSWORD).andReturn().getResponse().getStatus())))
                    .containsExactly(204);
            return null;
        }).when(keycloak).update(any(), any(), any(), any(), any(), any());
        send(put("/users/" + id(user)).with(admin()), "{\"fullName\":\"Nouveau Nom\",\"role\":\"SITE_MANAGER\","
                + "\"companyId\":\"" + C1 + "\"}").andExpect(status().isOk());
        choose(token, PASSWORD).andExpect(status().isNotFound());
        mvc.perform(get("/users/" + id(user)).with(admin())).andExpect(jsonPath("$.fullName").value("Nouveau Nom"));
    }

    static void lasts(String link, Duration life) {
        assertThat(Duration.between(Instant.now(), Instant.parse(JsonPath.read(link, "$.expiresAt"))))
                .isBetween(life.minusMinutes(1), life);
    }

    @Test
    void aNewLinkCancelsTheOldOneAndItsLifeDependsOnTheAccount() throws Exception {
        String user = user("durees@example.com", null, null);
        String first = newLink(id(user));
        lasts(first, Duration.ofHours(72));
        String second = newLink(id(user));   // jamais ouvert : encore un lien d'arrivée
        lasts(second, Duration.ofHours(72));
        choose(token(first), PASSWORD).andExpect(status().isNotFound());
        choose(token(second), PASSWORD).andExpect(status().isNoContent());

        String third = newLink(id(user));   // la personne a choisi son mot de passe
        lasts(third, Duration.ofHours(1));
        mvc.perform(get("/auth/password-links/" + token(third))).andExpect(jsonPath("$.purpose").value("RESET"));

        // mot de passe donné par l'administrateur, comptes d'avant cette version : on ne sait pas
        String given = newLink(id(user("donne@example.com", null, PASSWORD)));
        lasts(given, Duration.ofHours(24));
        mvc.perform(get("/auth/password-links/" + token(given))).andExpect(jsonPath("$.purpose").value("RESET"));
        lasts(newLink(U1), Duration.ofHours(24));
        mvc.perform(post("/users/" + UUID.randomUUID() + "/access-link").with(admin())).andExpect(status().isNotFound());
    }

    // --- E-mails ----------------------------------------------------------------------------------------------

    @Test
    void anInternalDomainNeverReceivesAnything() throws Exception {
        for (String[] account : new String[][] {{"a1@buildwise.tn", null}, {"a2@BuildWise.TN", null},
                {"a3@sous.buildwise.tn", null}, {"a4@example.com", "a4@buildwise.tn"}, {"a5@ｂuildwise.tn", null}}) {
            String link = newLink(id(user(account[0], account[1], null)));
            assertThat(JsonPath.<Boolean>read(link, "$.sent")).as(account[0]).isFalse();
            assertThat(JsonPath.<String>read(link, "$.sentTo")).isNull();
            // « mot de passe oublié » n'envoie rien non plus et n'annule pas le lien donné par l'administrateur
            jdbc.update("update user_profile set link_created_at = ? where email = ?",
                    Timestamp.from(Instant.now().minusSeconds(86400)), account[0]);
            forgot(account[0]).andExpect(status().isAccepted());
            verify(mail, after(300).never()).send(any(MimeMessage.class));
            mvc.perform(get("/auth/password-links/" + token(link))).andExpect(status().isOk());
        }
        // un domaine qui finit seulement par les mêmes lettres n'est pas interne ; l'adresse personnelle passe avant
        assertThat(JsonPath.<String>read(newLink(id(user("b1@monbuildwise.tn", null, null))), "$.sentTo"))
                .isEqualTo("b1@monbuildwise.tn");
        assertThat(JsonPath.<String>read(newLink(id(user("b2@buildwise.tn", "perso@example.com", null))), "$.sentTo"))
                .isEqualTo("perso@example.com");
        assertThat(to(mails(2).get(1))).isEqualTo("perso@example.com");
    }

    @Test
    void forgottenPassword() throws Exception {
        String user = user("oubli@buildwise.tn", "oubli@example.com", PASSWORD);
        for (String email : List.of("oubli@buildwise.tn", "OUBLI@buildwise.tn", "personne@example.com",
                "admin@buildwise.tn")) {
            forgot(email).andExpect(status().isAccepted()).andExpect(content().string("{}"));
        }
        MimeMessage sent = mails(1).get(0);   // un seul message en 2 minutes
        assertThat(to(sent)).isEqualTo("oubli@example.com");
        String text = text(sent);
        assertThat(text).contains("1 heure");
        String token = text.split("/#/acces/")[1].substring(0, 43);
        mvc.perform(get("/auth/password-links/" + token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.purpose").value("RESET"));

        // même après avoir servi, le lien compte dans les 2 minutes
        choose(token, PASSWORD).andExpect(status().isNoContent());
        forgot("oubli@buildwise.tn").andExpect(status().isAccepted());
        assertChanged(mails(2).get(1), "oubli@example.com");
        jdbc.update("update user_profile set link_created_at = ? where id = ?",
                Timestamp.from(Instant.now().minusSeconds(86400)), id(user));
        Callable<Integer> one = () -> forgot("oubli@buildwise.tn").andReturn().getResponse().getStatus();
        together(List.of(one, one, one));
        mails(3);
        forgot("pas-un-email").andExpect(status().isBadRequest());
    }

    // Le serveur d'e-mail bloque : la réponse part quand même, donc sa durée ne dit pas si le compte existe.
    @Test
    void forgottenPasswordAnswersBeforeTheMailIsSent() throws Exception {
        user("lent@example.com", null, PASSWORD);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch sending = new CountDownLatch(1);
        doAnswer(i -> {
            sending.countDown();
            release.await();
            return null;
        }).when(mail).send(any(MimeMessage.class));
        try {
            forgot("lent@example.com").andExpect(status().isAccepted());
            assertThat(sending.await(3, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            assertThat(release.getCount()).isEqualTo(1);
        } finally {
            release.countDown();
        }
    }

    @Test
    void aMailFailureBlocksNothingAndStaysDiscreet(CapturedOutput output) throws Exception {
        doThrow(new MailSendException("550 panne@example.com inconnu")).when(mail).send(any(MimeMessage.class));
        String request = submitted("panne@example.com", "Panne SA");
        String done = json(accept(request).andExpect(status().isCreated()).andExpect(jsonPath("$.link.sent").value(false))
                .andExpect(jsonPath("$.link.sentTo").isEmpty()));
        String token = JsonPath.read(done, "$.link.token");
        mvc.perform(get("/auth/password-links/" + token)).andExpect(status().isOk());
        assertThat(statusOf(request)).isEqualTo("ACCEPTED");
        assertThat(output).contains("e-mail non envoyé (MailSendException)").doesNotContain("panne@example.com", token);
    }

    @Test
    void theNameIsEscapedInTheMail() throws Exception {
        String user = user("eve@example.com", null, null);
        jdbc.update("update user_profile set full_name = ? where id = ?", "<img src=x>\n\nCliquez & gagnez", id(user));
        newLink(id(user));
        MimeMessage sent = mails(1).get(0);
        sent.saveChanges();
        sent.writeTo(new ByteArrayOutputStream());   // le message est complet et peut partir
        String[] versions = text(sent).split("<!doctype html>");
        assertThat(versions[0]).contains("Bonjour <img src=x> Cliquez & gagnez,");
        assertThat(versions[1]).contains("&lt;img src=x&gt; Cliquez &amp; gagnez").doesNotContain("<img src=x");
    }

    // --- Son propre compte ------------------------------------------------------------------------------------

    @Test
    void everyoneEditsHisOwnProfile() throws Exception {
        String user = user("moi@example.com", null, PASSWORD);
        String account = account(user);
        send(put("/me").with(as(account)), "{\"fullName\":\"Moi Même\",\"contactEmail\":\"perso@example.com\","
                + "\"role\":\"ADMIN\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("SITE_MANAGER"));
        verify(keycloak).update(account, "moi@example.com", "Moi Même", Role.SITE_MANAGER, Role.SITE_MANAGER,
                UUID.fromString(C1));
        mvc.perform(get("/me").with(as(account))).andExpect(jsonPath("$.fullName").value("Moi Même"))
                .andExpect(jsonPath("$.contactEmail").value("perso@example.com"));
        send(put("/me").with(as(account)), "{\"fullName\":\"Moi\",\"contactEmail\":\"pas-un-email\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.contactEmail").exists());

        // PUT /users/{id} : absent = inchangé, vide = effacé
        String edit = "{\"fullName\":\"Moi\",\"role\":\"SITE_MANAGER\",\"companyId\":\"" + C1 + "\"";
        send(put("/users/" + id(user)).with(admin()), edit + "}")
                .andExpect(jsonPath("$.contactEmail").value("perso@example.com"));
        send(put("/users/" + id(user)).with(admin()), edit + ",\"contactEmail\":\"\"}")
                .andExpect(jsonPath("$.contactEmail").isEmpty());
        send(put("/users/" + id(user)).with(admin()), edit + ",\"contactEmail\":\"b@example.com\"}")
                .andExpect(jsonPath("$.contactEmail").value("b@example.com"));
        // PUT /me : null = effacé
        send(put("/me").with(as(account)), "{\"fullName\":\"Moi\",\"contactEmail\":null}").andExpect(status().isOk())
                .andExpect(jsonPath("$.contactEmail").isEmpty());

        doThrow(new KeycloakUnavailableException("éteint")).when(keycloak)
                .update(any(), any(), any(), any(), any(), any());
        send(put("/me").with(as(account)), "{\"fullName\":\"Perdu\"}").andExpect(status().isServiceUnavailable());
        mvc.perform(get("/me").with(as(account))).andExpect(jsonPath("$.fullName").value("Moi"));
    }

    @Test
    void changingAPasswordNeedsTheCurrentOne() throws Exception {
        String user = user("change@example.com", null, null);
        String account = account(user);
        String token = token(newLink(id(user)));
        String body = "{\"currentPassword\":\"ancien\",\"newPassword\":\"" + PASSWORD + "\"}";
        when(login.login("change@example.com", "ancien")).thenThrow(new InvalidCredentialsException("non"))
                .thenReturn(new TokenResponse("a", "session", 900, "Bearer"));
        send(post("/me/password").with(as(account)), body).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Le mot de passe actuel est incorrect."));
        send(post("/me/password").with(as(account)), body.replace(PASSWORD, "court")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.newPassword").exists());
        verify(keycloak, never()).setPassword(any(), any());
        mvc.perform(get("/auth/password-links/" + token)).andExpect(status().isOk());

        send(post("/me/password").with(as(account)), body).andExpect(status().isNoContent());
        verify(keycloak).setPassword(account, PASSWORD);
        verify(login).logout("session");   // la session ouverte pour vérifier est refermée
        mvc.perform(get("/auth/password-links/" + token)).andExpect(status().isNotFound());
        assertChanged(mails(2).get(1), "change@example.com");   // le premier : le lien ; aucun pour les deux refus
    }

    @Test
    void secretsAreNotInToString() {
        assertThat(new LinkResponse("jeton-secret", Instant.now(), true, "x@example.com").toString())
                .doesNotContain("jeton-secret");
        assertThat(new PasswordSetRequest("jeton-secret", PASSWORD).toString()).doesNotContain("jeton-secret", PASSWORD);
        assertThat(new PasswordChangeRequest(PASSWORD, "autre-secret").toString()).doesNotContain(PASSWORD, "autre-secret");
    }

    // jeton non signé : la route ne lit que sub et sid, le jeton vient de Keycloak
    @Test
    void aPasswordChangedSinceTheSignInEndsTheSession() throws Exception {
        String jwt = new com.nimbusds.jwt.PlainJWT(new com.nimbusds.jwt.JWTClaimsSet.Builder().subject(K1)
                .claim("sid", "session-1").build()).serialize();
        when(login.refresh("r")).thenReturn(new com.dynamika.buildwise.identity.dto.TokenResponse(jwt, "r2", 900, "Bearer"));
        when(keycloak.closeIfPasswordChanged(K1, "session-1")).thenReturn(false).thenReturn(true)
                .thenThrow(new KeycloakUnavailableException("éteint"));
        for (int expected : new int[] {200, 401, 200}) {   // inchangé, changé, Keycloak muet : personne n'est déconnecté
            mvc.perform(post("/auth/refresh").contentType("application/json").content("{\"refreshToken\":\"r\"}"))
                    .andExpect(status().is(expected));
        }
    }
}
