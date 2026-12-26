package com.dynamika.buildwise.search.service;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dynamika.buildwise.search.enums.SearchType;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;
import org.springframework.data.elasticsearch.core.mapping.IndexCoordinates;
import tools.jackson.databind.json.JsonMapper;

class ElasticsearchSearchEngineTests {
    private final ElasticsearchOperations operations = mock(ElasticsearchOperations.class);
    private final ElasticsearchSearchEngine engine =
            new ElasticsearchSearchEngine(operations, JsonMapper.builder().build());

    @Test
    void fuzzyFrenchQueryTargetsNameAndIncludesPagination() {
        String query = engine.query("ordinatuer portable", SearchType.PROJECTS, null);

        assertTrue(query.contains("\"query\": \"ordinatuer portable\""));
        assertTrue(query.contains("\"fuzziness\": \"AUTO\""));
        assertTrue(query.contains("\"fields\": [\"name^5\", \"name.fuzzy^5\"]"));
        assertTrue(query.contains("\"prefix_length\": 0"));
        assertTrue(query.contains("\"bool\""));
    }

    @Test
    void projectQueryAlwaysFiltersToTheCurrentCompanyWhenProvided() {
        String query = engine.query("Rades", SearchType.PROJECTS, "company-123");

        assertTrue(query.contains("\"term\":{\"companyId\":\"company-123\"}"));
    }

    @Test
    void deleteRemovesDocumentFromItsIndexAndRefreshesTheSearchView() {
        IndexCoordinates coordinates = IndexCoordinates.of(SearchType.PROJECTS.index());
        IndexOperations indexOperations = mock(IndexOperations.class);
        when(operations.indexOps(coordinates)).thenReturn(indexOperations);
        UUID id = UUID.randomUUID();

        engine.delete(SearchType.PROJECTS, id);

        verify(operations).delete(id.toString(), coordinates);
        verify(indexOperations).refresh();
    }
}
