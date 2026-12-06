package com.example.junit.basic;

/** Small, dependency-free class used to demonstrate core JUnit Jupiter assertions. */
public class Calculator {

    /** Uses Math.addExact so integer overflow throws ArithmeticException. */
    public int add(int a, int b) {
        return Math.addExact(a, b);
    }

    public int divide(int a, int b) {
        if (b == 0) {
            throw new IllegalArgumentException("divisor must not be zero");
        }
        return a / b;
    }

    public boolean isPrime(int n) {
        if (n < 2) {
            return false;
        }
        for (int i = 2; (long) i * i <= n; i++) {
            if (n % i == 0) {
                return false;
            }
        }
        return true;
    }

    public long factorial(int n) {
        if (n < 0) {
            throw new IllegalArgumentException("n must be >= 0");
        }
        long result = 1L;
        for (int i = 2; i <= n; i++) {
            result = Math.multiplyExact(result, i);
        }
        return result;
    }

    public int parseOrZero(String raw) {
        if (raw == null || raw.isBlank()) {
            return 0;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Deliberately slow, used by @Timeout / assertTimeoutPreemptively demos. */
    public int slowSum(int n) throws InterruptedException {
        int sum = 0;
        for (int i = 1; i <= n; i++) {
            sum += i;
            Thread.sleep(1L);
        }
        return sum;
    }
}
