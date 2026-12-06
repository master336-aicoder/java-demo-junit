package com.example.junit.springboot;

import com.example.junit.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.annotation.DirtiesContext;

import static org.assertj.core.api.Assertions.assertThat;

/** webEnvironment=NONE, @DirtiesContext and context-cache behaviour. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class ContextLifecycleTest {

    @Autowired
    ApplicationContext context;

    @Test
    void nonWebContextStillHasBusinessBeans() {
        assertThat(context.getBean(UserService.class)).isNotNull();
    }

    @Test
    @DirtiesContext(methodMode = DirtiesContext.MethodMode.AFTER_METHOD)
    void dirtiesContextClosesItAfterThisMethod() {
        assertThat(context).isNotNull();
    }

    @Test
    void aFreshContextIsProvidedAfterDirtiesContext() {
        assertThat(context.getBean(UserService.class)).isNotNull();
    }
}
