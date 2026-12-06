package com.example.junit.jupiter;

import com.example.junit.basic.Calculator;
import com.example.junit.basic.TextTools;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertIterableEquals;
import static org.junit.jupiter.api.Assertions.assertLinesMatch;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** One method per assertion family; everything here is real, executed code. */
class AssertionsTest {

    private final Calculator calculator = new Calculator();

    @Test
    void equalityFamily() {
        assertEquals(4, calculator.add(2, 2));
        assertEquals(4, calculator.add(2, 2), "plain failure message");
        assertEquals(4, calculator.add(2, 2), () -> "lazily built failure message");
        assertEquals(1.0 / 3.0, 0.3333333, 1e-6, "double needs a delta");
        assertNotEquals(5, calculator.add(2, 2));
    }

    @Test
    void identityNullBooleanFamily() {
        String a = new String("x");
        String b = new String("x");
        assertSame(a, a);
        assertNotSame(a, b);
        assertNull(null);
        assertNotNull(calculator);
        assertTrue(calculator.isPrime(97));
        assertFalse(calculator.isPrime(1));
    }

    @Test
    void arrayIterableLinesFamily() {
        assertArrayEquals(new int[]{1, 2, 3}, new int[]{1, 2, 3});
        assertIterableEquals(List.of("a", "b"), List.of("a", "b"));
        assertLinesMatch(List.of("line-1", "line-2"), List.of("line-1", "line-2"));
        assertInstanceOf(String.class, "text");
    }

    @Test
    void groupedAssertionsReportAllFailures() {
        assertAll("calculator contract",
                () -> assertEquals(3, calculator.add(1, 2)),
                () -> assertTrue(calculator.isPrime(2)),
                () -> assertEquals(120L, calculator.factorial(5)),
                () -> assertFalse(TextTools.isBlank("x")));
    }

    @Test
    void exceptionFamily() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> calculator.divide(1, 0));
        assertTrue(ex.getMessage().contains("zero"));

        assertThrowsExactly(IllegalArgumentException.class,
                () -> calculator.divide(1, 0));

        ArithmeticException overflow = assertThrows(ArithmeticException.class,
                () -> calculator.add(Integer.MAX_VALUE, 1));
        assertNotNull(overflow);

        Integer value = assertDoesNotThrow(() -> calculator.divide(10, 2));
        assertEquals(5, value);
    }

    @Test
    void timeoutFamily() {
        assertTimeout(Duration.ofMillis(300), () -> Thread.sleep(5L));
        // Preemptive variant runs the executable in a separate thread and interrupts it.
        assertTimeoutPreemptively(Duration.ofMillis(300), () -> Thread.sleep(5L));
    }

    @Test
    void assertjFluentStyle() {
        assertThat(calculator.isPrime(97)).isTrue();
        assertThat(List.of(1, 2, 3)).hasSize(3).contains(2).startsWith(1);
        assertThat("JUnit 5").startsWith("JUnit").endsWith("5").contains(" ");
        assertThatThrownBy(() -> calculator.divide(1, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("zero");
    }
}
