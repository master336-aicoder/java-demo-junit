package com.example.junit.jupiter.support;

import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.AfterTestExecutionCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.BeforeTestExecutionCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.TestWatcher;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Declarative extension implementing six lifecycle callbacks plus TestWatcher.
 * It lives in its own compilation unit so that a CLASS-LEVEL @ExtendWith can
 * reference it (an annotation on a class declaration cannot resolve one of that
 * class's own nested types). Registered at class level in ExtensionShowcaseTest
 * so beforeAll/afterAll really fire, and also referenced by the composed
 * @SmokeTest annotation.
 */
public class TraceExtension implements
        BeforeAllCallback, BeforeEachCallback, BeforeTestExecutionCallback,
        AfterTestExecutionCallback, AfterEachCallback, AfterAllCallback, TestWatcher {

    public static final List<String> EVENTS = new CopyOnWriteArrayList<>();

    @Override public void beforeAll(ExtensionContext c) { EVENTS.add("beforeAll"); }
    @Override public void beforeEach(ExtensionContext c) { EVENTS.add("beforeEach"); }
    @Override public void beforeTestExecution(ExtensionContext c) { EVENTS.add("beforeTestExecution"); }
    @Override public void afterTestExecution(ExtensionContext c) { EVENTS.add("afterTestExecution"); }
    @Override public void afterEach(ExtensionContext c) { EVENTS.add("afterEach"); }
    @Override public void afterAll(ExtensionContext c) { EVENTS.add("afterAll"); }
    @Override public void testSuccessful(ExtensionContext c) { EVENTS.add("testSuccessful"); }
    @Override public void testFailed(ExtensionContext c, Throwable t) { EVENTS.add("testFailed"); }
    @Override public void testDisabled(ExtensionContext c, Optional<String> r) { EVENTS.add("testDisabled"); }
    @Override public void testAborted(ExtensionContext c, Throwable t) { EVENTS.add("testAborted"); }
}
