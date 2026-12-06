package com.example.junit.basic;

/** Used by @NullSource / @EmptySource / @CsvSource / implicit conversion demos. */
public final class TextTools {

    private TextTools() {
    }

    public static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public static String reverse(String value) {
        return new StringBuilder(value).reverse().toString();
    }

    public static long countWords(String value) {
        if (value == null || value.isBlank()) {
            return 0L;
        }
        return value.trim().split("\\s+").length;
    }

    public static boolean isPalindrome(String value) {
        if (value == null) {
            return false;
        }
        String normalized = value.replaceAll("[^a-zA-Z0-9]", "").toLowerCase();
        return normalized.equals(reverse(normalized));
    }
}
