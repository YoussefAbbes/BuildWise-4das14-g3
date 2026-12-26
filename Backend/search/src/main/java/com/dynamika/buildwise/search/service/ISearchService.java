package com.dynamika.buildwise.search.service;

import com.dynamika.buildwise.search.enums.SearchType;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface ISearchService {
    // type null : tous les index autorisés. Résultat : nom de l'index -> documents trouvés.
    Map<String, List<Map<String, Object>>> search(String q, SearchType type, int page, int size);

    <T> T save(SearchType type, T doc);

    void update(SearchType type, Map<String, Object> fields);

    Object find(SearchType type, UUID id);

    void delete(SearchType type, UUID id);

    void deleteByField(SearchType type, String field, UUID id);

    void renameProject(SearchType type, UUID projectId, String name);
}
