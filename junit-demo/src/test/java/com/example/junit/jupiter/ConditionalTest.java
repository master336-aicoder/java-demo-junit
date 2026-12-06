package com.example.junit.jupiter;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;
import org.junit.jupiter.api.condition.DisabledOnJre;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledForJreRange;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.condition.EnabledOnJre;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.JRE;
import org.junit.jupiter.api.condition.OS;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every condition below is written so it evaluates to ENABLED on both verified
 * environments (Windows 11 / Kylin V10 SP3, JDK 21). No test is silently skipped.
 */
class ConditionalTest {

    @Test
    @EnabledOnOs({OS.WINDOWS, OS.LINUX})
    void enabledOnWindowsOrLinux() {
        assertTrue(true);
    }

    @Test
    @DisabledOnOs(OS.SOLARIS)
    void disabledOnlyOnSolaris() {
        assertTrue(true);
    }

    @Test
    @EnabledOnJre(JRE.JAVA_21)
    void enabledOnJdk21() {
        assertTrue(true);
    }

    @Test
    @DisabledOnJre({JRE.JAVA_8, JRE.JAVA_11})
    void disabledOnLegacyJdks() {
        assertTrue(true);
    }

    @Test
    @EnabledForJreRange(min = JRE.JAVA_17)
    void enabledFromJava17Onwards() {
        assertTrue(true);
    }

    @Test
    @EnabledIfSystemProperty(named = "java.specification.version", matches = "2[0-9]")
    void enabledBySystemProperty() {
        assertTrue(true);
    }

    @Test
    @DisabledIfSystemProperty(named = "os.name", matches = "Solaris.*")
    void disabledBySystemPropertyPattern() {
        assertTrue(true);
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "PATH", matches = ".+")
    void enabledByEnvironmentVariable() {
        assertTrue(true);
    }

    @Test
    @DisabledIfEnvironmentVariable(named = "JUNIT_DEMO_NEVER_DEFINED", matches = ".*")
    void disabledByEnvironmentVariable() {
        assertTrue(true);
    }
}
