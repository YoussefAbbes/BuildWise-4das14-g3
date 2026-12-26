package com.dynamika.buildwise.search.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
    void everyWordIsFoundByItsBeginningOrWithATypo() {
        String query = engine.query("ordinatuer - port", SearchType.PROJECTS, null);

        for (String word : new String[] {"\"ordinatuer\"", "\"port\""}) {
            assertTrue(query.contains("{\"query\":" + word + ",\"fields\":[\"name^5\", \"name.fuzzy^5\"],\"type\":\"bool_prefix\""));
            assertTrue(query.contains("{\"query\":" + word + ",\"fields\":[\"name^5\", \"name.fuzzy^5\"],\"operator\":\"and\",\"fuzziness\":\"AUTO:4,8\",\"prefix_length\":1"));
        }
        assertFalse(query.contains("\"-\""));
    }

    // Sans mot, un "must" vide rendrait tout l'index.
    @Test
    void aQueryWithoutAnyWordFindsNothing() {
        assertEquals("{\"match_none\":{}}", engine.query("-- !", SearchType.PROJECTS, "company-123"));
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

    // Les noms montrés à l'écran trouvent les alertes, dès le début du mot et sans accent.
    @Test
    void anAlertIsFoundByTheNameOfItsKind() {
        assertTrue(engine.query("penur", SearchType.ALERTS, "c").contains("{\"terms\":{\"kind\":[\"MATERIAL_SHORTAGE\"]}}"));
        assertTrue(engine.query("Dépassement", SearchType.ALERTS, "c").contains("{\"terms\":{\"kind\":[\"BUDGET_OVERRUN\"]}}"));
        assertFalse(engine.query("penur", SearchType.TASKS, "c").contains("MATERIAL_SHORTAGE"));
    }
}
