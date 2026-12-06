package com.example.junit.jupiter;

import com.example.junit.suiteonly.SuiteAlphaTest;
import com.example.junit.suiteonly.SuiteBetaTest;
import org.junit.platform.suite.api.SelectClasses;
import org.junit.platform.suite.api.Suite;
import org.junit.platform.suite.api.SuiteDisplayName;

/**
 * JUnit Platform Suite engine (@Suite) aggregates existing test classes.
 * Requires junit-platform-suite-engine, which spring-boot-starter-test does NOT bring.
 * NOTE: Surefire also discovers the selected classes directly, so those two cases
 * run twice in one build. Production projects avoid that with @SelectPackages plus
 * Surefire <excludes> or by putting suites in a dedicated module (see blog).
 */
@Suite
@SuiteDisplayName("JUnit Platform Suite demo")
@SelectClasses({SuiteAlphaTest.class, SuiteBetaTest.class})
class SuiteDemoTest {
}
