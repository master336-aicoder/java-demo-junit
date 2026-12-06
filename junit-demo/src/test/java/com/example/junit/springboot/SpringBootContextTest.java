package com.example.junit.springboot;

import com.example.junit.JunitDemoApplication;
import com.example.junit.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * @SpringBootTest(properties/args/classes/webEnvironment) + the whole test property stack.
 * Both the @SpringBootTest(properties) and @TestPropertySource entries below deliberately
 * use the SAME value for demo.fromBootProps so the assertion is independent of their
 * relative precedence (which is explained in the blog).
 */
@SpringBootTest(
        classes = JunitDemoApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                "demo.fromBootProps=boot",
                "quote.base-url=https://props.example.com"
        },
        args = {"--demo.fromArgs=args"}
)
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "demo.fromTestPropertySource=tps",
        "demo.fromBootProps=boot"
})
class SpringBootContextTest {

    @DynamicPropertySource
    static void dynamicProperties(DynamicPropertyRegistry registry) {
        registry.add("demo.dynamic", () -> "dynamic-value");
    }

    @Autowired
    ApplicationContext context;

    @Autowired
    Environment environment;

    @Autowired
    UserService userService;

    /** Spring Framework 6.2 bean override: replaces the real Clock @Bean. */
    @MockitoBean
    Clock clock;

    @Test
    void contextLoads() {
        assertThat(context).isNotNull();
        assertThat(context.getBean(UserService.class)).isNotNull();
    }

    @Test
    void propertySourcesAreAllVisible() {
        assertThat(environment.getProperty("demo.fromBootProps")).isEqualTo("boot");
        assertThat(environment.getProperty("demo.fromTestPropertySource")).isEqualTo("tps");
        assertThat(environment.getProperty("demo.fromArgs")).isEqualTo("args");
        assertThat(environment.getProperty("demo.dynamic")).isEqualTo("dynamic-value");
        assertThat(environment.getProperty("demo.profile-marker"))
                .isEqualTo("from-application-test-yml");
        assertThat(environment.getProperty("quote.base-url"))
                .isEqualTo("https://props.example.com");
    }

    @Test
    void activeProfileIsApplied() {
        assertThat(Arrays.asList(environment.getActiveProfiles())).contains("test");
    }

    @Test
    @Transactional
    void mockitoBeanOverridesTheRealClock() {
        Instant fixed = Instant.parse("2030-06-01T00:00:00Z");
        when(clock.instant()).thenReturn(fixed);

        var saved = userService.register("ClockUser", "clock@example.com", 25);

        assertThat(saved.getCreatedAt()).isEqualTo(fixed);
        // @Transactional on a test method rolls back after the test, so the DB stays clean.
    }
}
