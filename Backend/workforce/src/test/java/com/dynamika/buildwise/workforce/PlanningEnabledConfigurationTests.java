package com.dynamika.buildwise.workforce;

import static org.assertj.core.api.Assertions.assertThat;

import com.dynamika.buildwise.workforce.client.PlanningClient;
import com.dynamika.buildwise.workforce.service.IPlanningService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = {
        "buildwise.sync.enabled=true",
        "buildwise.events.enabled=false",
        "buildwise.security.enabled=false",
        "eureka.client.enabled=false"
})
@ActiveProfiles("test")
class PlanningEnabledConfigurationTests {
    @Autowired
    private ApplicationContext context;

    @Test
    void enablesPlanningFeignClientOnlyWhenSyncIsEnabled() {
        assertThat(context.getBean(PlanningClient.class)).isNotNull();
        assertThat(context.getBean(IPlanningService.class)).isNotNull();
    }
}
