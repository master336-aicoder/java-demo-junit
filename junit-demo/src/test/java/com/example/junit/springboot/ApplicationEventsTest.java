package com.example.junit.springboot;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@RecordApplicationEvents
class ApplicationEventsTest {

    record DemoEvent(String message) {
    }

    @Autowired
    ApplicationEventPublisher publisher;

    @Autowired
    ApplicationEvents events;

    @Test
    void publishedEventsAreRecorded() {
        publisher.publishEvent(new DemoEvent("ping-from-junit"));

        assertThat(events.stream(DemoEvent.class))
                .anyMatch(event -> "ping-from-junit".equals(event.message()));
    }
}
