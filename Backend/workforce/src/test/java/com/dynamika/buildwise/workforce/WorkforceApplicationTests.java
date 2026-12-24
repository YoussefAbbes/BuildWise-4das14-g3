package com.dynamika.buildwise.workforce;

import static org.assertj.core.api.Assertions.assertThat;

import com.dynamika.buildwise.workforce.client.PlanningClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class WorkforceApplicationTests {
    @Autowired
    private ApplicationContext context;

    @Test
    void contextLoads() {
        assertThat(context.getBeansOfType(PlanningClient.class)).isEmpty();
        assertThat(context.getEnvironment().getProperty("buildwise.events.enabled", Boolean.class)).isFalse();
        assertThat(context.getEnvironment().getProperty("buildwise.security.enabled", Boolean.class)).isFalse();
    }
}
