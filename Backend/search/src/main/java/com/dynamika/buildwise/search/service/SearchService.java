package com.dynamika.buildwise.search.service;

import com.dynamika.buildwise.search.enums.SearchType;
import com.dynamika.buildwise.search.exception.NotFoundException;
import com.dynamika.buildwise.search.config.CompanyFilterConfig;
import com.meilisearch.sdk.Client;
import com.meilisearch.sdk.SearchRequest;
import com.meilisearch.sdk.exceptions.MeilisearchApiException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

@Service
public class SearchService implements ISearchService {
    private static final Set<String> ABSENT = Set.of("document_not_found", "index_not_found");

    private final Client client;
    private final JsonMapper json;   // le Jackson de Spring : UUID et enum en texte, comme dans les réponses REST

    public SearchService(Client client, JsonMapper json) {
        this.client = client;
        this.json = json;
    }

    @Override
    public Map<String, List<Map<String, Object>>> search(String q, SearchType type) {
        Map<String, List<Map<String, Object>>> result = new LinkedHashMap<>();
        for (SearchType t : type == null ? SearchType.values() : new SearchType[] {type}) {
            SearchRequest request = new SearchRequest(q);
            CompanyFilterConfig.filterFor(t).ifPresent(filter -> request.setFilter(new String[] {filter}));
            result.put(t.index(), List.copyOf(client.index(t.index()).search(request).getHits()));
        }
        return result;
    }

    // addDocuments remplace le document de même id. On attend la tâche : un GET juste après le voit.
    @Override
    public <T> T save(SearchType type, T doc) {
        String body = json.writeValueAsString(List.of(doc));
        client.waitForTask(client.index(type.index()).addDocuments(body, "id").getTaskUid());
        return doc;
    }

    // updateDocuments merges supplied fields into the document with the same id.
    @Override
    public void update(SearchType type, Map<String, Object> fields) {
        String body = json.writeValueAsString(List.of(fields));
        client.waitForTask(client.index(type.index()).updateDocuments(body, "id").getTaskUid());
    }

    @Override
    public Object find(SearchType type, UUID id) {
        try {
            return json.readValue(client.index(type.index()).getRawDocument(id.toString()), type.docClass());
        } catch (MeilisearchApiException e) {
            if (ABSENT.contains(e.getCode())) {
                throw new NotFoundException("document introuvable dans " + type.index() + " : " + id);
            }
            throw e;
        }
    }

    public Object find(SearchType type, UUID id, String companyId) {
        String companyFilter = CompanyFilterConfig.filterFor(type, companyId)
                .orElseThrow(() -> new IllegalArgumentException("L'index n'est pas cloisonné par entreprise."));
        SearchRequest request = new SearchRequest("")
                .setFilter(new String[] {"id = \"" + id + "\"", companyFilter})
                .setLimit(1);
        var hits = client.index(type.index()).search(request).getHits();
        if (hits.isEmpty()) {
            throw new NotFoundException("document introuvable dans " + type.index() + " : " + id);
        }
        return json.readValue(json.writeValueAsString(hits.get(0)), type.docClass());
    }

    // Meilisearch accepte de supprimer un id absent : pas de 404 ici.
    @Override
    public void delete(SearchType type, UUID id) {
        client.waitForTask(client.index(type.index()).deleteDocument(id.toString()).getTaskUid());
    }
}
