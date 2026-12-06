package com.example.junit.jupiter;

import com.example.junit.basic.Calculator;
import com.example.junit.basic.TextTools;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.RepetitionInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.DynamicContainer.dynamicContainer;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

class DynamicRepeatTimeoutTest {

    private final Calculator calculator = new Calculator();

    @TempDir(cleanup = CleanupMode.ON_SUCCESS)
    Path sharedTempDir;

    @RepeatedTest(value = 3, name = "repetition {currentRepetition}/{totalRepetitions} :: {displayName}")
    void repeatedTest(RepetitionInfo repetitionInfo, TestInfo testInfo) {
        assertTrue(repetitionInfo.getCurrentRepetition() >= 1);
        assertEquals(3, repetitionInfo.getTotalRepetitions());
        assertTrue(testInfo.getDisplayName().contains("repetition"));
    }

    @TestFactory
    Stream<DynamicTest> dynamicTestsFromStream() {
        return IntStream.rangeClosed(1, 8)
                .mapToObj(n -> dynamicTest("isPrime(" + n + ")",
                        () -> assertEquals(isPrimeReference(n), calculator.isPrime(n))));
    }

    @TestFactory
    Collection<DynamicNode> dynamicContainersWithNestedNodes() {
        return List.of(
                dynamicContainer("palindrome group", Stream.of(
                        dynamicTest("racecar is a palindrome",
                                () -> assertTrue(TextTools.isPalindrome("racecar"))),
                        dynamicTest("hello is not a palindrome",
                                () -> assertFalse(TextTools.isPalindrome("hello"))))),
                dynamicContainer("blank group", List.of(
                        dynamicTest("null is blank",
                                () -> assertTrue(TextTools.isBlank(null))))));
    }

    @Test
    @Timeout(value = 2, unit = TimeUnit.SECONDS)
    void methodLevelTimeout() throws InterruptedException {
        Thread.sleep(10L);
        assertTrue(true);
    }

    @Test
    void tempDirFieldInjection() throws IOException {
        Path file = sharedTempDir.resolve("note.txt");
        Files.writeString(file, "tempdir");
        assertEquals("tempdir", Files.readString(file));
    }

    private static boolean isPrimeReference(int n) {
        if (n < 2) {
            return false;
        }
        for (int i = 2; i * i <= n; i++) {
            if (n % i == 0) {
                return false;
            }
        }
        return true;
    }
}
