package com.example.junit.jupiter;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumingThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Assumptions abort a test (skipped), they do NOT fail it. */
class AssumptionsTest {

    @Test
    void assumeTrueContinuesWhenPreconditionHolds() {
        int javaMajor = Integer.parseInt(System.getProperty("java.specification.version", "21"));
        assumeTrue(javaMajor >= 17, "this sample targets JDK 17+");
        assertEquals(4, 2 + 2);
    }

    @Test
    void assumingThatRunsOnlyTheMatchingBranch() {
        AtomicBoolean skippedBranchExecuted = new AtomicBoolean(false);
        assumingThat(false, () -> skippedBranchExecuted.set(true));
        assertTrue(!skippedBranchExecuted.get(), "the false branch must not run");

        assumingThat(true, () -> assertEquals("ok", "ok"));
    }

    @Test
    void assumeTrueWithMessageSupplier() {
        assumeTrue(System.getProperty("os.name") != null,
                () -> "os.name is always set by the JVM");
        assertTrue(true);
    }
}
