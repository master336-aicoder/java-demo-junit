package com.example.junit.jupiter;

import com.example.junit.basic.Calculator;
import com.example.junit.basic.TextTools;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.aggregator.ArgumentsAccessor;
import org.junit.jupiter.params.converter.ArgumentConversionException;
import org.junit.jupiter.params.converter.ConvertWith;
import org.junit.jupiter.params.converter.JavaTimeConversionPattern;
import org.junit.jupiter.params.converter.SimpleArgumentConverter;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsProvider;
import org.junit.jupiter.params.provider.ArgumentsSource;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;
import java.time.Month;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/** Every built-in @ArgumentsSource plus conversion, aggregation and display names. */
class ParameterizedSourcesTest {

    private final Calculator calculator = new Calculator();

    @ParameterizedTest(name = "[{index}] {0} + {1} = {2}")
    @CsvSource({"1, 2, 3", "0, 0, 0", "-1, 1, 0", "2147483646, 1, 2147483647"})
    void csvSource(int a, int b, int expected) {
        assertEquals(expected, calculator.add(a, b));
    }

    @ParameterizedTest
    @CsvSource(value = {"null, true", "'', true", "'  ', true", "abc, false"},
            nullValues = "null")
    void csvSourceNullValues(String input, boolean blankExpected) {
        assertEquals(blankExpected, TextTools.isBlank(input));
    }

    @ParameterizedTest(name = "{index} -> isPrime({0})")
    @ValueSource(ints = {2, 3, 5, 7, 11, 97})
    void valueSourcePrimitives(int candidate) {
        assertTrue(calculator.isPrime(candidate));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t", "\n"})
    void valueSourceStrings(String blank) {
        assertTrue(TextTools.isBlank(blank));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void valueSourceBooleans(boolean flag) {
        assertEquals(flag, flag);
    }

    @ParameterizedTest
    @ValueSource(classes = {String.class, Integer.class, java.time.Instant.class})
    void valueSourceClasses(Class<?> type) {
        assertNotNull(type.getSimpleName());
    }

    /** Multiple sources on one method are merged by JUnit. */
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "  \t  "})
    void nullEmptyAndBlank(String value) {
        assertTrue(TextTools.isBlank(value));
    }

    @ParameterizedTest
    @NullSource
    void nullOnly(String value) {
        assertTrue(TextTools.isBlank(value));
    }

    @ParameterizedTest
    @EnumSource(value = Month.class, names = {"JANUARY", "MARCH", "DECEMBER"},
            mode = EnumSource.Mode.INCLUDE)
    void enumSourceInclude(Month month) {
        assertTrue(month.getValue() == 1 || month.getValue() == 3 || month.getValue() == 12);
    }

    @ParameterizedTest
    @EnumSource(value = Month.class, mode = EnumSource.Mode.MATCH_ALL, names = "^(JANUARY|FEBRUARY)$")
    void enumSourceRegex(Month month) {
        assertTrue(month.getValue() <= 2);
    }

    @ParameterizedTest(name = "{index}: {0}, age={1}, adult={2}")
    @CsvFileSource(resources = "/users.csv", numLinesToSkip = 1)
    void csvFileSource(String name, int age, boolean adult) {
        assertEquals(adult, age >= 18, "row for " + name);
    }

    @ParameterizedTest
    @MethodSource("userProvider")
    void methodSourceByName(String name, int age, boolean adult) {
        assertEquals(adult, age >= 18, "user " + name);
    }

    static Stream<Arguments> userProvider() {
        return Stream.of(
                arguments("Explicit-A", 20, true),
                arguments("Explicit-B", 16, false),
                arguments("Explicit-C", 18, true));
    }

    /** When @MethodSource has no value, JUnit looks for a static method with the same name. */
    @ParameterizedTest
    @MethodSource
    void methodSourceByConvention(int candidate) {
        assertTrue(calculator.isPrime(candidate));
    }

    static Stream<Integer> methodSourceByConvention() {
        return Stream.of(2, 13, 31);
    }

    @ParameterizedTest
    @ArgumentsSource(LabelArgumentsProvider.class)
    void argumentsSource(String label) {
        assertTrue(label.startsWith("provider-"));
    }

    static class LabelArgumentsProvider implements ArgumentsProvider {
        @Override
        public Stream<? extends Arguments> provideArguments(org.junit.jupiter.api.extension.ExtensionContext context) {
            return Stream.of(arguments("provider-1"), arguments("provider-2"));
        }
    }

    @ParameterizedTest
    @CsvSource({"JAVA, 21, 5"})
    void argumentsAccessor(ArgumentsAccessor accessor) {
        assertEquals("JAVA", accessor.getString(0));
        assertEquals(21, accessor.getInteger(1));
        assertEquals(5, accessor.getInteger(2));
        assertEquals(3, accessor.size());
    }

    /** JUnit implicitly converts a String argument to the declared parameter type. */
    @ParameterizedTest
    @ValueSource(strings = {"0", "1", "7", "20"})
    void implicitStringToInt(int value) {
        assertEquals(value, calculator.parseOrZero(String.valueOf(value)));
    }

    @ParameterizedTest
    @ValueSource(strings = "2026-12-06")
    void javaTimeConversion(@JavaTimeConversionPattern("yyyy-MM-dd") LocalDate date) {
        assertEquals(2026, date.getYear());
        assertEquals(Month.DECEMBER, date.getMonth());
    }

    record Pair(String key, int value) {
    }

    static class PairConverter extends SimpleArgumentConverter {
        @Override
        protected Object convert(Object source, Class<?> targetType) throws ArgumentConversionException {
            String[] parts = String.valueOf(source).split(":");
            if (parts.length != 2) {
                throw new ArgumentConversionException("expected key:value, got " + source);
            }
            return new Pair(parts[0], Integer.parseInt(parts[1]));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"alpha:1", "beta:2"})
    void explicitConverter(@ConvertWith(PairConverter.class) Pair pair) {
        assertTrue(pair.key().equals("alpha") || pair.key().equals("beta"));
        assertTrue(pair.value() > 0);
    }

    @ParameterizedTest
    @ValueSource(strings = {"A man, a plan, a canal: Panama", "racecar", "hello"})
    void builtInParametersPlusTestInfo(String value, TestInfo info) {
        assertNotNull(info.getDisplayName());
        assertEquals(TextTools.isPalindrome(value),
                value.toLowerCase().contains("racecar")
                        || value.toLowerCase().contains("panama"));
        assertFalse(value.isEmpty());
    }
}
