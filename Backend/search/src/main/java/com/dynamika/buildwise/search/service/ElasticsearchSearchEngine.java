package com.dynamika.buildwise.search.service;

import com.dynamika.buildwise.search.config.CompanyFilterConfig;
import com.dynamika.buildwise.search.enums.AlertKind;
import com.dynamika.buildwise.search.enums.SearchType;
import com.dynamika.buildwise.search.exception.NotFoundException;
import com.dynamika.buildwise.search.security.RoleRules;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;
import org.springframework.data.elasticsearch.core.document.Document;
import org.springframework.data.elasticsearch.core.mapping.IndexCoordinates;
import org.springframework.data.elasticsearch.core.query.IndexQuery;
import org.springframework.data.elasticsearch.core.query.DeleteQuery;
import org.springframework.data.elasticsearch.core.query.Query;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.elasticsearch.core.query.StringQuery;
import org.springframework.data.elasticsearch.core.query.UpdateQuery;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

@Service
public class ElasticsearchSearchEngine implements SearchEngine {
    private static final int MAX_WORDS = 8;

    private final ElasticsearchOperations operations;
    private final JsonMapper json;

    public ElasticsearchSearchEngine(ElasticsearchOperations operations, JsonMapper json) {
        this.operations = operations;
        this.json = json;
    }

    @Override
    public Map<String, List<Map<String, Object>>> search(String q, SearchType type, int page, int size) {
        Map<String, List<Map<String, Object>>> results = new LinkedHashMap<>();
        for (SearchType candidate : type == null ? SearchType.values() : new SearchType[] {type}) {
            String companyId = CompanyFilterConfig.isScoped(candidate)
                    ? CompanyFilterConfig.currentCompanyId().orElse(null) : null;
            StringQuery query = new StringQuery(query(q, candidate, companyId));
            query.setPageable(PageRequest.of(page, size));
            var hits = operations.search(query, Map.class, coordinates(candidate));
            List<Map<String, Object>> documents = new ArrayList<>();
            hits.getSearchHits().forEach(hit -> documents.add(stringKeyMap(hit.getContent())));
            results.put(candidate.index(), List.copyOf(documents));
        }
        return results;
    }

    @Override
    public <T> T save(SearchType type, T doc) {
        Map<String, Object> source = toMap(doc);
        Object id = source.get("id");
        if (id == null) {
            throw new IllegalArgumentException("Un document Search doit contenir un id.");
        }
        index(type, id.toString(), source);
        return doc;
    }

    @Override
    public void update(SearchType type, Map<String, Object> fields) {
        Object id = fields.get("id");
        if (id == null) {
            throw new IllegalArgumentException("Une mise à jour Search doit contenir un id.");
        }
        Object existing = operations.get(id.toString(), Map.class, coordinates(type));
        Map<String, Object> merged = existing == null ? new LinkedHashMap<>() : stringKeyMap(existing);
        merged.putAll(fields);
        index(type, id.toString(), merged);
    }

    @Override
    public Object find(SearchType type, UUID id) {
        Map<String, Object> source = getMap(type, id.toString());
        return json.readValue(json.writeValueAsString(source), type.docClass());
    }

    @Override
    public Object find(SearchType type, UUID id, String companyId) {
        Map<String, Object> source = getMap(type, id.toString());
        if (!companyId.equals(String.valueOf(source.get("companyId")))) {
            throw new NotFoundException("document introuvable dans " + type.index() + " : " + id);
        }
        return json.readValue(json.writeValueAsString(source), type.docClass());
    }

    @Override
    public void delete(SearchType type, UUID id) {
        operations.delete(id.toString(), coordinates(type));
        operations.indexOps(coordinates(type)).refresh();
    }

    @Override
    public void deleteByField(SearchType type, String field, UUID id) {
        Query query = new StringQuery("""
                {"term":{"%s":%s}}
                """.formatted(field, json.writeValueAsString(id.toString())));
        operations.delete(DeleteQuery.builder(query).build(), Map.class, coordinates(type));
        operations.indexOps(coordinates(type)).refresh();
    }

    @Override
    public void renameProject(SearchType type, UUID projectId, String name) {
        Query query = new StringQuery("""
                {"term":{"projectId":%s}}
                """.formatted(json.writeValueAsString(projectId.toString())));
        operations.updateByQuery(UpdateQuery.builder(query).withLang("painless")
                .withScript("ctx._source.project = params.name").withParams(Map.of("name", name)).build(),
                coordinates(type));
        operations.indexOps(coordinates(type)).refresh();
    }

    private void index(SearchType type, String id, Map<String, Object> source) {
        IndexQuery indexQuery = IndexQuery.builder().withId(id).withObject(source).build();
        operations.index(indexQuery, coordinates(type));
        operations.indexOps(coordinates(type)).refresh();
    }

    private Map<String, Object> getMap(SearchType type, String id) {
        Object result = operations.get(id, Map.class, coordinates(type));
        if (result == null) {
            throw new NotFoundException("document introuvable dans " + type.index() + " : " + id);
        }
        return stringKeyMap(result);
    }

    private Map<String, Object> toMap(Object value) {
        return stringKeyMap(json.readValue(json.writeValueAsString(value), Object.class));
    }

    private static Map<String, Object> stringKeyMap(Object value) {
        if (!(value instanceof Map<?, ?> source)) {
            throw new IllegalStateException("Elasticsearch a retourné un document qui n'est pas un objet.");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        source.forEach((key, item) -> {
            if (!(key instanceof String name)) {
                throw new IllegalStateException("Le document Elasticsearch contient une clé non textuelle.");
            }
            result.put(name, item);
        });
        return result;
    }

    String query(String q, SearchType type, String companyId) {
        String fields = switch (type) {
            case PROJECTS -> "[\"name^5\", \"name.fuzzy^5\"]";
            case WORKERS -> "[\"fullName^5\", \"fullName.fuzzy^5\", \"skills^2\", \"skills.fuzzy^2\"]";
            case MATERIALS -> "[\"name^5\", \"name.fuzzy^5\"]";
            case ALERTS -> "[\"project^4\", \"project.fuzzy^4\", \"detail^2\", \"detail.fuzzy^2\", \"kind\"]";
            case TASKS -> "[\"name^5\", \"name.fuzzy^5\", \"project^3\", \"project.fuzzy^3\", "
                    + "\"requiredSkill^2\", \"requiredSkill.fuzzy^2\", \"status\"]";
            case BUDGETS -> "[\"project^4\", \"project.fuzzy^4\", \"category^3\", \"category.fuzzy^3\", "
                    + "\"source^2\", \"source.fuzzy^2\", \"description^2\", \"description.fuzzy^2\", \"recordType\"]";
        };
        List<String> filters = new ArrayList<>();
        if (companyId != null) {
            filters.add("{\"term\":{\"companyId\":%s}}".formatted(json.writeValueAsString(companyId)));
        }
        if (type == SearchType.ALERTS) {
            filters.add("{\"terms\":{\"kind\":%s}}".formatted(json.writeValueAsString(RoleRules.readableAlerts())));
        }
        List<String> words = Arrays.stream(q.split("[^\\p{L}\\p{N}'’]+")).filter(w -> !w.isEmpty()).limit(MAX_WORDS)
                .map(w -> word(json.writeValueAsString(w), fields, type == SearchType.ALERTS ? kinds(w) : "")).toList();
        if (words.isEmpty()) {
            return "{\"match_none\":{}}";
        }
        return """
                {"bool":{"must":[%s],"filter":[%s]}}
                """.formatted(String.join(",", words), String.join(",", filters));
    }

    // Chaque mot doit être trouvé, dans n'importe quel champ : par son début, ou avec une faute
    // (une dès 4 lettres, deux dès 8 ; jamais la première lettre, sinon « lac » trouve « la »).
    private static String word(String word, String fields, String more) {
        return """
                {"bool":{"should":[
                  {"multi_match":{"query":%1$s,"fields":%2$s,"type":"bool_prefix","boost":2}},
                  {"multi_match":{"query":%1$s,"fields":%2$s,"operator":"and","fuzziness":"AUTO:4,8","prefix_length":1}}%3$s
                ]}}""".formatted(word, fields, more);
    }

    // « pénurie » : les alertes dont c'est le type, même si leur texte ne le dit pas
    private String kinds(String word) {
        List<AlertKind> named = Arrays.stream(AlertKind.values()).filter(k -> k.named(word)).toList();
        return named.isEmpty() ? "" : ",{\"terms\":{\"kind\":%s}}".formatted(json.writeValueAsString(named));
    }

    private static IndexCoordinates coordinates(SearchType type) {
        return IndexCoordinates.of(type.index());
    }
}
