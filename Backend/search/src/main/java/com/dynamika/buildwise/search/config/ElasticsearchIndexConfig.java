package com.dynamika.buildwise.search.config;

import com.dynamika.buildwise.search.enums.SearchType;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;
import org.springframework.data.elasticsearch.core.document.Document;
import org.springframework.data.elasticsearch.core.mapping.IndexCoordinates;

@Configuration
@Profile("!test")
public class ElasticsearchIndexConfig {
    private static final String SETTINGS = """
            {
              "number_of_shards": 1,
              "analysis": {
                "analyzer": {
                  "buildwise_french": {
                    "type": "custom",
                    "tokenizer": "standard",
                    "filter": ["lowercase", "french_elision", "asciifolding", "french_stemmer"]
                  }
                },
                "filter": {
                  "french_elision": {
                    "type": "elision",
                    "articles_case": true,
                    "articles": ["l", "m", "t", "qu", "n", "s", "j", "d", "c", "jusqu", "quoiqu", "lorsqu", "puisqu"]
                  },
                  "french_stemmer": {
                    "type": "stemmer",
                    "language": "french"
                  }
                }
              }
            }
            """;

    @Bean
    CommandLineRunner initializeElasticsearch(ElasticsearchOperations operations) {
        return args -> {
            for (SearchType type : SearchType.values()) {
                IndexOperations index = operations.indexOps(IndexCoordinates.of(type.index()));
                if (!index.exists()) {
                    index.create(Document.parse(SETTINGS), mapping(type));
                } else {
                    index.putMapping(mapping(type));
                }
            }
        };
    }

    private static Document mapping(SearchType type) {
        String fields = switch (type) {
            case PROJECTS -> """
                    "companyId":{"type":"keyword"},
                    "name":{"type":"text","analyzer":"buildwise_french","fields":{"fuzzy":{"type":"text","analyzer":"standard"}}},
                    "status":{"type":"keyword"}
                    """;
            case WORKERS -> """
                    "companyId":{"type":"keyword"},
                    "fullName":{"type":"text","analyzer":"buildwise_french","fields":{"fuzzy":{"type":"text","analyzer":"standard"}}},
                    "skills":{"type":"text","analyzer":"buildwise_french","fields":{"fuzzy":{"type":"text","analyzer":"standard"}}},
                    "score":{"type":"double"}
                    """;
            case MATERIALS -> """
                    "name":{"type":"text","analyzer":"buildwise_french","fields":{"fuzzy":{"type":"text","analyzer":"standard"}}}
                    """;
            case ALERTS -> """
                    "companyId":{"type":"keyword"},
                    "projectId":{"type":"keyword"},
                    "project":{"type":"text","analyzer":"buildwise_french","fields":{"fuzzy":{"type":"text","analyzer":"standard"}}},
                    "kind":{"type":"keyword"},
                    "detail":{"type":"text","analyzer":"buildwise_french","fields":{"fuzzy":{"type":"text","analyzer":"standard"}}}
                    """;
            case TASKS -> """
                    "companyId":{"type":"keyword"},
                    "projectId":{"type":"keyword"},
                    "project":{"type":"text","analyzer":"buildwise_french","fields":{"fuzzy":{"type":"text","analyzer":"standard"}}},
                    "name":{"type":"text","analyzer":"buildwise_french","fields":{"fuzzy":{"type":"text","analyzer":"standard"}}},
                    "status":{"type":"keyword"},
                    "requiredSkill":{"type":"text","analyzer":"buildwise_french","fields":{"fuzzy":{"type":"text","analyzer":"standard"}}},
                    "plannedEnd":{"type":"date"},
                    "progress":{"type":"integer"}
                    """;
            case BUDGETS -> """
                    "companyId":{"type":"keyword"},
                    "projectId":{"type":"keyword"},
                    "project":{"type":"text","analyzer":"buildwise_french","fields":{"fuzzy":{"type":"text","analyzer":"standard"}}},
                    "recordType":{"type":"keyword"},
                    "category":{"type":"text","analyzer":"buildwise_french","fields":{"fuzzy":{"type":"text","analyzer":"standard"}}},
                    "amount":{"type":"double"},
                    "source":{"type":"text","analyzer":"buildwise_french","fields":{"fuzzy":{"type":"text","analyzer":"standard"}}},
                    "description":{"type":"text","analyzer":"buildwise_french","fields":{"fuzzy":{"type":"text","analyzer":"standard"}}},
                    "occurredAt":{"type":"date"},
                    "budgetLineId":{"type":"keyword"}
                    """;
        };
        return Document.parse("""
                {
                  "properties": {
                    "id":{"type":"keyword"},
                    %s
                  }
                }
                """.formatted(fields));
    }
}
