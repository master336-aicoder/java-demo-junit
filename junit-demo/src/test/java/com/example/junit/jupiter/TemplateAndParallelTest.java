package com.example.junit.jupiter;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestTemplate;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.Extension;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolver;
import org.junit.jupiter.api.extension.TestTemplateInvocationContext;
import org.junit.jupiter.api.extension.TestTemplateInvocationContextProvider;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.api.parallel.ResourceLock;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

class TemplateAndParallelTest {

    /** @TestTemplate is NOT a test by itself: a provider expands it into N invocations. */
    @TestTemplate
    @ExtendWith(LabelTemplateProvider.class)
    void testTemplateWithCustomInvocationContexts(String label) {
        assertTrue(Set.of("A", "B", "C").contains(label));
    }

    public static class LabelTemplateProvider implements TestTemplateInvocationContextProvider {

        @Override
        public boolean supportsTestTemplate(ExtensionContext context) {
            return true;
        }

        @Override
        public Stream<TestTemplateInvocationContext> provideTestTemplateInvocationContexts(
                ExtensionContext context) {
            return Stream.of(contextFor("A"), contextFor("B"), contextFor("C"));
        }

        private TestTemplateInvocationContext contextFor(String label) {
            return new TestTemplateInvocationContext() {
                @Override
                public String getDisplayName(int invocationIndex) {
                    return "invocation-" + invocationIndex + "-" + label;
                }

                @Override
                public List<Extension> getAdditionalExtensions() {
                    ParameterResolver resolver = new ParameterResolver() {
                        @Override
                        public boolean supportsParameter(ParameterContext pc, ExtensionContext ec) {
                            return pc.getParameter().getType() == String.class;
                        }

                        @Override
                        public Object resolveParameter(ParameterContext pc, ExtensionContext ec) {
                            return label;
                        }
                    };
                    return List.of(resolver);
                }
            };
        }
    }

    /**
     * Parallelism annotations are inert while
     * junit.jupiter.execution.parallel.enabled=false (see junit-platform.properties).
     * The blog shows the exact switch to flip plus why Spring tests need @ResourceLock.
     */
    @Nested
    @Execution(ExecutionMode.CONCURRENT)
    @ResourceLock("demo-shared-counter")
    class ParallelExamples {

        @Test
        void parallelCandidateOne() {
            assertTrue(true);
        }

        @Test
        void parallelCandidateTwo() {
            assertTrue(true);
        }

        @Test
        void parallelCandidateThree() {
            assertTrue(true);
        }
    }
}
