package com.dynamika.buildwise.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dynamika.buildwise.identity.client.KeycloakAdminClient;
import com.dynamika.buildwise.identity.enums.Role;
import com.dynamika.buildwise.identity.exception.KeycloakUnavailableException;
import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

// Tourne sur H2 (mode MySQL), sans MySQL, ni Eureka, ni Keycloak : les vraies tables sont créées par Hibernate, les
// données de départ (SeedData) sont insérées comme en vrai, et un faux Keycloak note les appels qu'il reçoit.
// Chaque test crée ses propres entreprises et utilisateurs ; les données de départ ne sont que lues.
// le vrai secret n'est jamais dans le dépôt (variable d'environnement) : les tests en posent un à eux
@SpringBootTest(properties = "buildwise.keycloak.client-secret=secret-de-test")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class IdentityApplicationTests {

    static final String C1 = "c0000000-0000-0000-0000-000000000001";
    static final String C2 = "c0000000-0000-0000-0000-000000000002";
    static final String U1 = "80000000-0000-0000-0000-000000000001";
    static final String K1 = "10000000-0000-0000-0000-000000000001";
    static final String NOTHING = "00000000-0000-0000-0000-0000000000ff";
    static final String PASSWORD = "Secret-1234";

    // --- Le faux Keycloak -------------------------------------------------------------------------------------

    record Call(String method, String path, String authorization, String body) {
        @Override
        public String toString() { return method + " " + path; }
    }

    static final String ADMIN = "/admin/realms/buildwise";
    static final String TOKEN = "/realms/buildwise/protocol/openid-connect/token";
    static final String CERTS = "/realms/buildwise/protocol/openid-connect/certs";

    static final List<Call> calls = new CopyOnWriteArrayList<>();
    static final ExecutorService threads = Executors.newCachedThreadPool();
    static volatile int certsCalls;       // clés publiques demandées depuis le démarrage (calls.clear() ne l'efface pas)
    static HttpServer keycloak;
    static RSAKey key;
    static volatile String failing;       // "MÉTHODE chemin" d'un seul appel qui échoue
    static volatile int failingStatus;    // 0 = connexion coupée sans réponse, -1 = réponse trop lente
    static volatile String newId;         // l'id donné au prochain compte

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) throws Exception {
        key = new RSAKeyGenerator(2048).keyID("test").generate();
        keycloak = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        keycloak.setExecutor(threads);
        keycloak.createContext("/", IdentityApplicationTests::answer);
        keycloak.start();
        r.add("buildwise.keycloak.url", () -> "http://127.0.0.1:" + keycloak.getAddress().getPort());
    }

    static void answer(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        Call call = new Call(ex.getRequestMethod(), path, ex.getRequestHeaders().getFirst("Authorization"),
                new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        calls.add(call);
        if (path.equals(CERTS)) certsCalls++;
        if (call.toString().equals(failing)) {
            if (failingStatus == 0) {
                ex.close();
                return;
            }
            if (failingStatus == -1) {
                try {
                    Thread.sleep(6000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                ex.close();
                return;
            }
            reply(ex, failingStatus, "{\"errorMessage\":\"refus\"}");
        } else if (path.equals(TOKEN)) {
            reply(ex, 200, "{\"access_token\":\"jeton-admin\",\"refresh_token\":\"session-de-test\",\"expires_in\":60,\"token_type\":\"Bearer\"}");
        } else if (path.equals(CERTS)) {
            reply(ex, 200, new JWKSet(key).toString());   // toString ne donne que la clé publique
        } else if (path.startsWith(ADMIN + "/roles/")) {
            reply(ex, 200, role(path.substring(path.lastIndexOf('/') + 1)));
        } else if (call.toString().equals("POST " + ADMIN + "/users")) {
            ex.getResponseHeaders().add("Location", "http://keycloak:8180" + path + "/" + newId);
            reply(ex, 201, "");
        } else {
            reply(ex, 204, "");
        }
    }

    static void reply(HttpExchange ex, int status, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
        ex.getResponseBody().write(body);
        ex.close();
    }

    static String role(String name) {
        return "{\"id\":\"id-" + name + "\",\"name\":\"" + name + "\",\"composite\":false}";
    }

    static void fail(String call, int status) {
        failing = call;
        failingStatus = status;
    }

    @BeforeEach
    void reset() {
        failing = null;
        newId = UUID.randomUUID().toString();
    }

    @AfterAll
    static void stop() {
        keycloak.stop(0);
        threads.shutdownNow();
    }

    /** Les appels reçus depuis le dernier calls.clear(). */
    static List<String> received() {
        return calls.stream().map(Call::toString).toList();
    }

    static Call received(String call) {
        return calls.stream().filter(c -> c.toString().equals(call)).findFirst().orElseThrow();
    }

    // --- Outils -----------------------------------------------------------------------------------------------

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired KeycloakAdminClient client;

    static String company(String name, String city) {
        return "{\"name\":\"" + name + "\",\"city\":\"" + city + "\"}";
    }

    static String registration(String email, String fullName, String role, String companyId) {
        return "{\"email\":\"" + email + "\",\"fullName\":\"" + fullName + "\",\"password\":\"" + PASSWORD + "\","
                + "\"role\":\"" + role + "\",\"companyId\":\"" + companyId + "\"}";
    }

    static String userUpdate(String fullName, String role, String companyId) {
        return "{\"fullName\":\"" + fullName + "\",\"role\":\"" + role + "\",\"companyId\":\"" + companyId + "\"}";
    }

    ResultActions send(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
                       String body) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body));
    }

    static String id(MvcResult r) throws Exception {
        return JsonPath.read(r.getResponse().getContentAsString(), "$.id");
    }

    String createCompany(String name) throws Exception {
        return id(send(post("/companies"), company(name, "Tunis")).andExpect(status().isCreated()).andReturn());
    }

    /** Inscrit un SITE_MANAGER et oublie les appels que cela a faits à Keycloak. */
    String register(String email, String companyId) throws Exception {
        String id = id(send(post("/registrations"), registration(email, "Test Inscrit", "SITE_MANAGER", companyId))
                .andExpect(status().isCreated()).andReturn());
        calls.clear();
        return id;
    }

    int profiles(String email) {
        return jdbc.queryForObject("select count(*) from user_profile where email = ?", Integer.class, email);
    }

    static String token(String subject, RSAKey signer, Instant expires) throws Exception {
        SignedJWT t = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("test").build(),
                new JWTClaimsSet.Builder().subject(subject).expirationTime(Date.from(expires)).build());
        t.sign(new RSASSASigner(signer));
        return "Bearer " + t.serialize();
    }

    // --- Tests ------------------------------------------------------------------------------------------------

    @Test
    void servesOpenApi() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("BuildWise - identity"))
                .andExpect(jsonPath("$.paths['/companies']").exists())
                .andExpect(jsonPath("$.paths['/companies/{id}']").exists())
                .andExpect(jsonPath("$.paths['/registrations'].post").exists())
                .andExpect(jsonPath("$.paths['/users'].get").exists())
                .andExpect(jsonPath("$.paths['/users'].post").doesNotExist())
                .andExpect(jsonPath("$.paths['/users/{id}'].put").exists())
                .andExpect(jsonPath("$.paths['/users/{id}'].delete").exists())
                // le jeton n'est pas un paramètre de l'API : il se donne par le bouton Authorize
                .andExpect(jsonPath("$.paths['/me'].get.parameters").doesNotExist())
                .andExpect(jsonPath("$.paths['/me'].get.security[0].bearer").exists());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    // Les données de départ : les ids fixes que les autres services et le realm Keycloak utilisent.
    @Test
    void seedDataIsThere() throws Exception {
        mvc.perform(get("/companies/" + C1)).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Dynamika Construction"))
                .andExpect(jsonPath("$.city").value("Tunis"));
        mvc.perform(get("/companies")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + C2 + "')].name").value("Bâtisseurs du Sahel"));
        mvc.perform(get("/users/" + U1)).andExpect(status().isOk())
                .andExpect(jsonPath("$.keycloakId").value(K1))
                .andExpect(jsonPath("$.email").value("admin@buildwise.tn"))
                .andExpect(jsonPath("$.fullName").value("Amine Admin"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.companyId").value(C1));
        mvc.perform(get("/users").param("companyId", C2)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value("80000000-0000-0000-0000-000000000003"))
                .andExpect(jsonPath("$[0].keycloakId").value("10000000-0000-0000-0000-000000000003"))
                .andExpect(jsonPath("$[0].role").value("SITE_MANAGER"));
        mvc.perform(get("/users")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.email == 'chef.projet@buildwise.tn')].role").value("PROJECT_MANAGER"));
        mvc.perform(get("/users/" + NOTHING)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("utilisateur introuvable : " + NOTHING));
    }

    @Test
    void companyCrud() throws Exception {
        String id = createCompany("Carthage Travaux");
        String other = createCompany("Cap Bon BTP");

        mvc.perform(get("/companies/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Carthage Travaux"));
        send(post("/companies"), company("Carthage Travaux", "Bizerte")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("une entreprise porte déjà ce nom : Carthage Travaux"));

        // garder son propre nom n'est pas un conflit ; prendre celui d'une autre en est un
        send(put("/companies/" + id), company("Carthage Travaux", "Bizerte")).andExpect(status().isOk());
        send(put("/companies/" + id), company("Cap Bon BTP", "Bizerte")).andExpect(status().isConflict());
        // relu dans une nouvelle transaction : la modification a bien été écrite
        mvc.perform(get("/companies/" + id)).andExpect(jsonPath("$.name").value("Carthage Travaux"))
                .andExpect(jsonPath("$.city").value("Bizerte"));
        send(put("/companies/" + NOTHING), company("x", "y")).andExpect(status().isNotFound());

        mvc.perform(delete("/companies/" + other)).andExpect(status().isNoContent());
        mvc.perform(get("/companies/" + other)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("entreprise introuvable : " + other));
        mvc.perform(delete("/companies/" + other)).andExpect(status().isNotFound());

        // une entreprise qui a encore des utilisateurs ne se supprime pas
        mvc.perform(delete("/companies/" + C2)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("l'entreprise a encore des utilisateurs : " + C2));
        mvc.perform(get("/companies/" + C2)).andExpect(status().isOk());
    }

    @Test
    void registrationCreatesTheAccountThenTheProfile(CapturedOutput output) throws Exception {
        String companyId = createCompany("Inscriptions SA");
        calls.clear();
        String email = "nadia@inscriptions.tn";
        String id = id(send(post("/registrations"), registration(email, "Nadia Ben Achats", "PURCHASING_MANAGER", companyId))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.keycloakId").value(newId))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.fullName").value("Nadia Ben Achats"))
                .andExpect(jsonPath("$.role").value("PURCHASING_MANAGER"))
                .andExpect(jsonPath("$.companyId").value(companyId))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andReturn());

        String roleMapping = "POST " + ADMIN + "/users/" + newId + "/role-mappings/realm";
        assertThat(received()).containsExactly("POST " + TOKEN, "GET " + ADMIN + "/roles/PURCHASING_MANAGER",
                "POST " + ADMIN + "/users", roleMapping);
        assertThat(received("POST " + TOKEN).body().split("&")).containsExactlyInAnyOrder(
                "grant_type=client_credentials", "client_id=identity-service", "client_secret=secret-de-test");
        assertThat(calls.subList(1, 4)).allMatch(c -> c.authorization().equals("Bearer jeton-admin"));

        String account = received("POST " + ADMIN + "/users").body();
        assertThat(JsonPath.<String>read(account, "$.username")).isEqualTo(email);
        assertThat(JsonPath.<String>read(account, "$.email")).isEqualTo(email);
        assertThat(JsonPath.<Boolean>read(account, "$.emailVerified")).isTrue();
        assertThat(JsonPath.<Boolean>read(account, "$.enabled")).isTrue();
        assertThat(JsonPath.<String>read(account, "$.firstName")).isEqualTo("Nadia Ben");
        assertThat(JsonPath.<String>read(account, "$.lastName")).isEqualTo("Achats");
        assertThat(JsonPath.<List<String>>read(account, "$.attributes.companyId")).containsExactly(companyId);
        assertThat(JsonPath.<String>read(account, "$.credentials[0].type")).isEqualTo("password");
        assertThat(JsonPath.<String>read(account, "$.credentials[0].value")).isEqualTo(PASSWORD);
        assertThat(JsonPath.<Boolean>read(account, "$.credentials[0].temporary")).isFalse();
        // la représentation lue est renvoyée telle quelle, dans une liste
        assertThat(JsonPath.<String>read(received(roleMapping).body(), "$[0].id")).isEqualTo("id-PURCHASING_MANAGER");
        assertThat(JsonPath.<String>read(received(roleMapping).body(), "$[0].name")).isEqualTo("PURCHASING_MANAGER");

        mvc.perform(get("/users/" + id)).andExpect(status().isOk()).andExpect(jsonPath("$.keycloakId").value(newId));
        mvc.perform(get("/companies/" + companyId)).andExpect(status().isOk());
        // la capture fonctionne (ligne du contrôleur), et le mot de passe n'est pas dans les logs
        assertThat(output).contains("requête reçue sur le port").doesNotContain(PASSWORD);

        // nom d'un seul mot : il sert deux fois, Keycloak exige les deux
        newId = UUID.randomUUID().toString();
        calls.clear();
        send(post("/registrations"), registration("solo@inscriptions.tn", " Solo ", "EXECUTIVE", companyId))
                .andExpect(status().isCreated());
        account = received("POST " + ADMIN + "/users").body();
        assertThat(JsonPath.<String>read(account, "$.firstName")).isEqualTo("Solo");
        assertThat(JsonPath.<String>read(account, "$.lastName")).isEqualTo("Solo");
    }

    // 404 et 409 sont décidés avant d'appeler Keycloak.
    @Test
    void registrationRefusedBeforeKeycloak() throws Exception {
        calls.clear();
        send(post("/registrations"), registration("x@refus.tn", "X Y", "ADMIN", NOTHING)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("entreprise introuvable : " + NOTHING));
        send(post("/registrations"), registration("admin@buildwise.tn", "X Y", "ADMIN", C1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("e-mail déjà utilisé : admin@buildwise.tn"));
        // Keycloak ne distingue pas les majuscules
        send(post("/registrations"), registration("Admin@BuildWise.tn", "X Y", "ADMIN", C1))
                .andExpect(status().isConflict());
        assertThat(received()).isEmpty();
    }

    @Test
    void keycloakRefusals() throws Exception {
        String body = registration("refus@keycloak.tn", "X Y", "ADMIN", C1);
        fail("POST " + ADMIN + "/users", 409);
        send(post("/registrations"), body).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("un compte Keycloak existe déjà pour cet e-mail"));
        fail("POST " + ADMIN + "/users", 400);
        send(post("/registrations"), body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Keycloak refuse ce compte : nom, e-mail ou mot de passe non accepté"));
        assertThat(profiles("refus@keycloak.tn")).isZero();
    }

    @Test
    void keycloakDownGives503AndNoProfile() throws Exception {
        String email = "panne@keycloak.tn";
        String body = registration(email, "X Y", "ADMIN", C1);
        // 0 = connexion coupée, 500 = erreur de Keycloak, 401 = mauvais secret, -1 = plus lent que les 5 s permises
        for (int failure : new int[] {0, 500, 401, -1}) {
            fail("POST " + TOKEN, failure);
            send(post("/registrations"), body).andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.detail").value("Keycloak indisponible, réessayez plus tard"));
        }
        fail("POST " + ADMIN + "/users", 0);
        send(post("/registrations"), body).andExpect(status().isServiceUnavailable());
        assertThat(profiles(email)).isZero();

        // le compte est créé, mais son rôle échoue : le compte est supprimé
        calls.clear();
        fail("POST " + ADMIN + "/users/" + newId + "/role-mappings/realm", 500);
        send(post("/registrations"), body).andExpect(status().isServiceUnavailable());
        assertThat(received()).endsWith("DELETE " + ADMIN + "/users/" + newId);
        assertThat(profiles(email)).isZero();

        // personne n'écoute sur ce port
        KeycloakAdminClient nobody = new KeycloakAdminClient("http://127.0.0.1:1", "buildwise", "a", "b");
        assertThatThrownBy(() -> nobody.create(email, "X Y", PASSWORD, Role.ADMIN, UUID.fromString(C1)))
                .isInstanceOf(KeycloakUnavailableException.class);
    }

    // La base refuse le profil (ce keycloakId est déjà pris, colonne unique) : le compte créé est supprimé.
    @Test
    void accountIsDeletedWhenTheProfileCannotBeSaved() throws Exception {
        calls.clear();
        newId = K1;
        send(post("/registrations"), registration("compensation@keycloak.tn", "X Y", "ADMIN", C1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("contrainte de la base non respectée"));
        assertThat(received()).endsWith("POST " + TOKEN, "DELETE " + ADMIN + "/users/" + K1);
        assertThat(profiles("compensation@keycloak.tn")).isZero();

        // la suppression échoue aussi : c'est l'erreur d'origine qui est rendue
        fail("DELETE " + ADMIN + "/users/" + K1, 500);
        send(post("/registrations"), registration("compensation@keycloak.tn", "X Y", "ADMIN", C1))
                .andExpect(status().isConflict());
    }

    @Test
    void userUpdateGoesToKeycloakFirst() throws Exception {
        String companyId = createCompany("Modifications SA");
        String email = "modif@keycloak.tn";
        String id = register(email, C1);
        String user = ADMIN + "/users/" + newId;

        send(put("/users/" + id), userUpdate("Test Promu", "EXECUTIVE", companyId)).andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Test Promu"))
                .andExpect(jsonPath("$.role").value("EXECUTIVE"))
                .andExpect(jsonPath("$.companyId").value(companyId));
        assertThat(received()).containsExactly("POST " + TOKEN, "PUT " + user,
                "GET " + ADMIN + "/roles/EXECUTIVE", "POST " + user + "/role-mappings/realm",
                "GET " + ADMIN + "/roles/SITE_MANAGER", "DELETE " + user + "/role-mappings/realm");
        // compte complet (Keycloak 24+ efface les attributs absents), sans toucher au mot de passe
        String account = received("PUT " + user).body();
        assertThat(JsonPath.<String>read(account, "$.username")).isEqualTo(email);
        assertThat(JsonPath.<String>read(account, "$.email")).isEqualTo(email);
        assertThat(JsonPath.<String>read(account, "$.firstName")).isEqualTo("Test");
        assertThat(JsonPath.<String>read(account, "$.lastName")).isEqualTo("Promu");
        assertThat(JsonPath.<List<String>>read(account, "$.attributes.companyId")).containsExactly(companyId);
        assertThat(account).doesNotContain("credentials");
        assertThat(JsonPath.<String>read(received("POST " + user + "/role-mappings/realm").body(), "$[0].name"))
                .isEqualTo("EXECUTIVE");
        assertThat(JsonPath.<String>read(received("DELETE " + user + "/role-mappings/realm").body(), "$[0].name"))
                .isEqualTo("SITE_MANAGER");

        // même rôle : aucun appel sur les rôles
        calls.clear();
        send(put("/users/" + id), userUpdate("Test Final", "EXECUTIVE", companyId)).andExpect(status().isOk());
        assertThat(received()).containsExactly("POST " + TOKEN, "PUT " + user);

        // Keycloak éteint, ou compte disparu : rien ne change dans la base
        fail("PUT " + user, 0);
        send(put("/users/" + id), userUpdate("Perdu", "ADMIN", C1)).andExpect(status().isServiceUnavailable());
        fail("DELETE " + user + "/role-mappings/realm", 500);
        send(put("/users/" + id), userUpdate("Perdu", "ADMIN", C1)).andExpect(status().isServiceUnavailable());
        fail("PUT " + user, 404);
        send(put("/users/" + id), userUpdate("Perdu", "ADMIN", C1)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("compte ou rôle introuvable dans Keycloak"));
        mvc.perform(get("/users/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Test Final"))
                .andExpect(jsonPath("$.role").value("EXECUTIVE"))
                .andExpect(jsonPath("$.companyId").value(companyId))
                .andExpect(jsonPath("$.email").value(email));

        failing = null;
        calls.clear();
        send(put("/users/" + NOTHING), userUpdate("x", "ADMIN", C1)).andExpect(status().isNotFound());
        send(put("/users/" + id), userUpdate("x", "ADMIN", NOTHING)).andExpect(status().isNotFound());
        assertThat(received()).isEmpty();
    }

    @Test
    void userDeleteRemovesTheAccountToo() throws Exception {
        String id = register("suppr@keycloak.tn", C1);
        String call = "DELETE " + ADMIN + "/users/" + newId;

        fail(call, 0);
        mvc.perform(delete("/users/" + id)).andExpect(status().isServiceUnavailable());
        // realm introuvable (404 sur le jeton) : ce n'est pas un compte déjà supprimé
        fail("POST " + TOKEN, 404);
        mvc.perform(delete("/users/" + id)).andExpect(status().isServiceUnavailable());
        mvc.perform(get("/users/" + id)).andExpect(status().isOk());

        failing = null;
        calls.clear();
        mvc.perform(delete("/users/" + id)).andExpect(status().isNoContent());
        assertThat(received()).containsExactly("POST " + TOKEN, call);
        mvc.perform(get("/users/" + id)).andExpect(status().isNotFound());
        mvc.perform(delete("/users/" + id)).andExpect(status().isNotFound());

        // compte déjà absent de Keycloak : le profil part quand même
        newId = UUID.randomUUID().toString();
        String other = register("suppr2@keycloak.tn", C1);
        fail("DELETE " + ADMIN + "/users/" + newId, 404);
        mvc.perform(delete("/users/" + other)).andExpect(status().isNoContent());
        assertThat(profiles("suppr2@keycloak.tn")).isZero();
    }

    @Test
    void invalidBodiesGive400WithTheFields() throws Exception {
        calls.clear();
        send(post("/companies"), "{\"name\":\" \"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.city").exists());
        send(post("/registrations"), "{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.fullName").exists())
                .andExpect(jsonPath("$.errors.password").doesNotExist())   // facultatif : la personne choisira le sien
                .andExpect(jsonPath("$.errors.role").exists())
                .andExpect(jsonPath("$.errors.companyId").exists());
        for (String password : List.of("", "court", "         ")) {   // donné, il doit être correct
            send(post("/registrations"), registration("a@b.tn", "X Y", "ADMIN", C1).replace(PASSWORD, password))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.password").exists());
        }
        send(post("/registrations"), registration("pas-un-email", "X Y", "ADMIN", C1).replace(PASSWORD, "court"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists())
                .andExpect(jsonPath("$.errors.fullName").doesNotExist());
        // rôle hors de l'enum
        send(post("/registrations"), registration("a@b.tn", "X Y", "BOSS", C1)).andExpect(status().isBadRequest());
        send(put("/users/" + U1), "{\"fullName\":\"\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.fullName").exists())
                .andExpect(jsonPath("$.errors.role").exists())
                .andExpect(jsonPath("$.errors.companyId").exists());
        assertThat(received()).isEmpty();
    }

    // Les vrais appels HTTP à Keycloak, du compte sans mot de passe à la personne qui choisit puis change le sien.
    @Test
    void passwordCallsSentToKeycloak(CapturedOutput output) throws Exception {
        calls.clear();
        String email = "lien@keycloak.tn";
        String id = id(send(post("/registrations"), registration(email, "Test Lien", "SITE_MANAGER", C1)
                .replace("\"password\":\"" + PASSWORD + "\",", "")).andExpect(status().isCreated()).andReturn());
        String generated = JsonPath.read(received("POST " + ADMIN + "/users").body(), "$.credentials[0].value");
        assertThat(generated).hasSize(43);

        // e-mails éteints par défaut : le lien est rendu, rien n'est envoyé
        String token = JsonPath.read(mvc.perform(post("/users/" + id + "/access-link")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.sent").value(false)).andExpect(jsonPath("$.sentTo").isEmpty())
                .andReturn().getResponse().getContentAsString(), "$.token");
        String body = "{\"token\":\"" + token + "\",\"password\":\"" + PASSWORD + "\"}";
        String reset = "PUT " + ADMIN + "/users/" + newId + "/reset-password";
        String logout = "POST " + ADMIN + "/users/" + newId + "/logout";
        for (int[] refusal : new int[][] {{400, 400}, {500, 503}}) {   // le lien reste utilisable
            fail(reset, refusal[0]);
            send(post("/auth/password"), body).andExpect(status().is(refusal[1]));
        }
        fail(logout, 500);
        send(post("/auth/password"), body).andExpect(status().isServiceUnavailable());
        failing = null;
        calls.clear();
        send(post("/auth/password"), body).andExpect(status().isNoContent());
        assertThat(received()).containsExactly("POST " + TOKEN, reset, "POST " + TOKEN, logout);
        String sent = received(reset).body();
        assertThat(JsonPath.<String>read(sent, "$.type")).isEqualTo("password");
        assertThat(JsonPath.<String>read(sent, "$.value")).isEqualTo(PASSWORD);
        assertThat(JsonPath.<Boolean>read(sent, "$.temporary")).isFalse();
        send(post("/auth/password"), body).andExpect(status().isNotFound());

        // changer : une connexion pour vérifier, sa session refermée, puis le nouveau mot de passe
        calls.clear();
        String change = "{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"Nouveau-1234\"}";
        send(post("/me/password").with(jwt().jwt(j -> j.subject(newId))), change).andExpect(status().isNoContent());
        assertThat(received()).containsExactly("POST " + TOKEN, "POST " + TOKEN.replace("/token", "/logout"),
                "POST " + TOKEN, reset);
        assertThat(received("POST " + TOKEN).body()).contains("grant_type=password", "username=lien%40keycloak.tn");
        calls.clear();
        fail("POST " + TOKEN, 401);
        send(post("/me/password").with(jwt().jwt(j -> j.subject(newId))), change).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Le mot de passe actuel est incorrect."));
        assertThat(received()).containsExactly("POST " + TOKEN);
        assertThat(output).doesNotContain(token, PASSWORD, generated, "Nouveau-1234");
    }

    // Sécurité éteinte : /me et tout ce qui est dessous exigent quand même un jeton.
    @Test
    void meAlwaysNeedsAToken() throws Exception {
        send(put("/me"), "{\"fullName\":\"X\"}").andExpect(status().isUnauthorized());
        send(post("/me/password"), "{}").andExpect(status().isUnauthorized());
    }

    @Test
    void meReadsTheSubjectOfTheToken() throws Exception {
        mvc.perform(get("/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/me").header("Authorization", "Bearer nimporte.quoi")).andExpect(status().isUnauthorized());
        mvc.perform(get("/me").with(jwt().jwt(j -> j.subject(K1)))).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(U1))
                .andExpect(jsonPath("$.email").value("admin@buildwise.tn"))
                .andExpect(jsonPath("$.companyId").value(C1));
        mvc.perform(get("/me").with(jwt().jwt(j -> j.subject(NOTHING)))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("aucun profil pour ce compte : " + NOTHING));
    }

    // De vrais jetons signés, vérifiés par le vrai décodeur. Les clés ne sont demandées à Keycloak qu'au premier jeton :
    // le service démarre donc même si Keycloak est éteint. (Seul test qui en envoie : certs n'a jamais été appelé avant.)
    @Test
    void signedTokensAndLazyKeys() throws Exception {
        assertThat(certsCalls).isZero();
        Instant later = Instant.now().plusSeconds(300);
        mvc.perform(get("/me").header("Authorization", token(K1, key, later))).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(U1));
        assertThat(certsCalls).isPositive();
        // signé par une autre clé, puis périmé
        RSAKey stranger = new RSAKeyGenerator(2048).keyID("test").generate();
        mvc.perform(get("/me").header("Authorization", token(K1, stranger, later))).andExpect(status().isUnauthorized());
        mvc.perform(get("/me").header("Authorization", token(K1, key, Instant.now().minusSeconds(300))))
                .andExpect(status().isUnauthorized());
    }

    // Sans jeton, tout sauf /me est ouvert (les autres tests n'en envoient pas non plus), et sans session.
    @Test
    void openRoutesWorkWithoutAToken() throws Exception {
        for (String path : List.of("/companies", "/companies/" + C1, "/users", "/users/" + U1, "/v3/api-docs",
                "/actuator/health", "/actuator/info")) {
            MvcResult r = mvc.perform(get(path)).andExpect(status().isOk()).andReturn();
            assertThat(r.getRequest().getSession(false)).isNull();
        }
    }

    // Les réglages de la base : ids en texte de 36 caractères, clé étrangère et colonnes uniques dans les tables.
    @Test
    void databaseSettings() throws Exception {
        String typeSql = "select data_type || '(' || character_maximum_length || ')' from information_schema.columns "
                + "where lower(table_name) = ? and lower(column_name) = ?";
        assertThat(jdbc.queryForObject(typeSql, String.class, "company", "id")).isEqualTo("CHARACTER(36)");
        assertThat(jdbc.queryForObject(typeSql, String.class, "user_profile", "id")).isEqualTo("CHARACTER(36)");
        assertThat(jdbc.queryForObject(typeSql, String.class, "user_profile", "company_id")).isEqualTo("CHARACTER(36)");

        // un id généré par Hibernate est enregistré sous la même forme que ceux de SeedData
        String id = createCompany("Réglages SA");
        assertThat(jdbc.queryForObject("select id from company where name = 'Réglages SA'", String.class)).isEqualTo(id);
        // la clé étrangère et les colonnes uniques existent dans les tables
        String insert = "insert into user_profile (id, keycloak_id, email, full_name, role, company_id) "
                + "values (?, ?, ?, 'x', 'ADMIN', ?)";
        String free = UUID.randomUUID().toString();
        for (Object[] row : new Object[][] {{free, free, "fk@x.tn", NOTHING}, {free, K1, "k@x.tn", C1},
                {free, free, "admin@buildwise.tn", C1}}) {
            assertThatThrownBy(() -> jdbc.update(insert, row))
                    .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        }
        assertThatThrownBy(() -> jdbc.update("insert into company (id, name, city) values (?, 'Réglages SA', 'x')", free))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }
}
