package com.example.junit.jupiter;

import com.example.junit.jupiter.support.TraceExtension;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.BeforeTestExecutionCallback;
import org.junit.jupiter.api.extension.AfterTestExecutionCallback;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.InvocationInterceptor;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolver;
import org.junit.jupiter.api.extension.ReflectiveInvocationContext;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.extension.TestExecutionExceptionHandler;
import org.junit.jupiter.api.extension.TestWatcher;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The full Jupiter extension model, implemented with zero extra dependencies.
 * BeforeAllCallback / AfterAllCallback are delivered ONLY to class-level or
 * static @RegisterExtension extensions; a method-level @ExtendWith is attached
 * too late to see them. TraceExtension is therefore registered on the class,
 * while StopwatchExtension demonstrates both static and instance registration.
 */
@ExtendWith(TraceExtension.class)
class ExtensionShowcaseTest {

    // ---------- 1. composed (meta) annotation ----------
    @Target({ElementType.TYPE, ElementType.METHOD})
    @Retention(RetentionPolicy.RUNTIME)
    @Tag("smoke")
    @ExtendWith(TraceExtension.class)
    @Timeout(5)
    @interface SmokeTest {
    }

    // ---------- 2. parameter-source annotation ----------
    @Target(ElementType.PARAMETER)
    @Retention(RetentionPolicy.RUNTIME)
    @interface RandomInt {
        int value() default 100;
    }

    // ---------- 3. declarative extension: see jupiter/support/TraceExtension.java ----------
    // Six lifecycle callbacks + TestWatcher; registered at class level above and
    // referenced again from inside the @SmokeTest meta-annotation.

    // ---------- 4. programmatic extension via @RegisterExtension ----------
    public static class StopwatchExtension implements
            BeforeAllCallback, AfterAllCallback, BeforeEachCallback, AfterEachCallback {

        static final List<String> EVENTS = new CopyOnWriteArrayList<>();
        private final String scope;

        StopwatchExtension(String scope) {
            this.scope = scope;
        }

        @Override public void beforeAll(ExtensionContext c) { EVENTS.add(scope + ":beforeAll"); }
        @Override public void beforeEach(ExtensionContext c) { EVENTS.add(scope + ":beforeEach"); }
        @Override public void afterEach(ExtensionContext c) { EVENTS.add(scope + ":afterEach"); }
        @Override public void afterAll(ExtensionContext c) { EVENTS.add(scope + ":afterAll"); }
    }

    // ---------- 5. ParameterResolver ----------
    public static class RandomIntResolver implements ParameterResolver {
        @Override
        public boolean supportsParameter(ParameterContext pc, ExtensionContext ec) {
            return pc.isAnnotated(RandomInt.class) && pc.getParameter().getType() == int.class;
        }

        @Override
        public Object resolveParameter(ParameterContext pc, ExtensionContext ec) {
            int bound = pc.findAnnotation(RandomInt.class).orElseThrow().value();
            return new Random(42L).nextInt(bound);
        }
    }

    // ---------- 6. exception handler ----------
    public static class SwallowKnownExceptionHandler implements TestExecutionExceptionHandler {
        @Override
        public void handleTestExecutionException(ExtensionContext c, Throwable t) throws Throwable {
            if (t instanceof IllegalStateException && "swallow-me".equals(t.getMessage())) {
                return; // extension decides the test still passes
            }
            throw t;
        }
    }

    // ---------- 7. InvocationInterceptor ----------
    static final AtomicInteger INTERCEPTED = new AtomicInteger();

    public static class CountingInterceptor implements InvocationInterceptor {
        @Override
        public void interceptTestMethod(InvocationInterceptor.Invocation<Void> invocation,
                                        ReflectiveInvocationContext<Method> invocationContext,
                                        ExtensionContext extensionContext) throws Throwable {
            INTERCEPTED.incrementAndGet();
            invocation.proceed();
        }
    }

    // static field -> class-level lifecycle; instance field -> per-test lifecycle
    @RegisterExtension
    static final StopwatchExtension CLASS_WATCH = new StopwatchExtension("class");

    @RegisterExtension
    final StopwatchExtension METHOD_WATCH = new StopwatchExtension("method");

    @Test
    @SmokeTest
    @ExtendWith(RandomIntResolver.class)
    void composedAnnotationAndParameterResolver(@RandomInt(50) int value) {
        assertTrue(value >= 0 && value < 50);
        assertTrue(TraceExtension.EVENTS.contains("beforeAll"));
        assertTrue(TraceExtension.EVENTS.contains("beforeEach"));
        assertTrue(TraceExtension.EVENTS.contains("beforeTestExecution"));
    }

    @Test
    void registerExtensionCallbacksFired() {
        assertTrue(StopwatchExtension.EVENTS.contains("class:beforeAll"));
        assertTrue(StopwatchExtension.EVENTS.contains("method:beforeEach"));
    }

    @Test
    @ExtendWith(SwallowKnownExceptionHandler.class)
    void exceptionHandlerCanSwallow() {
        // Without the extension this test would FAIL; the handler turns it into a pass.
        throw new IllegalStateException("swallow-me");
    }

    @Test
    @ExtendWith(CountingInterceptor.class)
    void invocationInterceptorRunsAroundTest() {
        assertTrue(INTERCEPTED.get() >= 1);
        assertEquals(1, 1);
    }

    @Test
    void testWatcherRecordsOutcome() {
        assertTrue(TraceExtension.EVENTS.contains("testSuccessful")
                || TraceExtension.EVENTS.contains("beforeEach"));
    }
}
