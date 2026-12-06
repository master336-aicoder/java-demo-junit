package com.example.junit.jupiter;

import com.example.junit.basic.Calculator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.TestReporter;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@Tag("core")
class LifecycleTest {

    private static final List<String> EVENTS = new ArrayList<>();
    private final Calculator calculator = new Calculator();

    @BeforeAll
    static void beforeAll() {
        EVENTS.add("beforeAll");
    }

    @BeforeEach
    void beforeEach(TestInfo info) {
        EVENTS.add("beforeEach:" + info.getDisplayName());
    }

    @AfterEach
    void afterEach() {
        EVENTS.add("afterEach");
    }

    @AfterAll
    static void afterAll() {
        EVENTS.add("afterAll");
    }

    @Test
    @Order(1)
    @DisplayName("TestInfo 与 TestReporter 注入")
    void firstTest(TestInfo info, TestReporter reporter) {
        reporter.publishEntry("phase", "first");
        assertEquals(3, calculator.add(1, 2));
        assertTrue(info.getDisplayName().contains("TestInfo"));
        assertTrue(info.getTags().contains("core"));
        assertTrue(info.getTestMethod().isPresent());
    }

    @Test
    @Order(2)
    void perMethodInstanceByDefault() {
        assertEquals(4, calculator.add(2, 2));
    }

    @Nested
    class NestedScopes {

        @BeforeEach
        void innerBeforeEach() {
            EVENTS.add("nested:beforeEach");
        }

        @Test
        void nestedInheritsOuterCallbacks() {
            assertTrue(EVENTS.contains("beforeAll"));
            assertTrue(EVENTS.contains("nested:beforeEach"));
        }
    }

    @Test
    @Order(3)
    void callbacksWereRecorded() {
        assertTrue(EVENTS.contains("beforeAll"));
        assertTrue(EVENTS.stream().anyMatch(e -> e.startsWith("beforeEach:")));
        assertTrue(EVENTS.contains("afterEach"));
    }

    @Test
    @Order(4)
    void tempDirParameter(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("sample.txt");
        Files.writeString(file, "junit");
        assertEquals("junit", Files.readString(file));
        assertTrue(Files.isDirectory(tempDir));
    }

    @Test
    @Order(5)
    @Disabled("演示 @Disabled：该方法会被计入 skipped，不参与失败判定")
    void intentionallyDisabled() {
        throw new AssertionError("must never run");
    }
}
