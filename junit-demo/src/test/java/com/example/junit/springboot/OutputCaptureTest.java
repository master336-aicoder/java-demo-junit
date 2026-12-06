package com.example.junit.springboot;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class OutputCaptureTest {

    @Test
    void capturesStdout(CapturedOutput output) {
        System.out.println("captured-stdout-junit-demo");
        assertThat(output).contains("captured-stdout-junit-demo");
    }

    @Test
    void capturesStderr(CapturedOutput output) {
        System.err.println("captured-stderr-junit-demo");
        assertThat(output.getErr()).contains("captured-stderr-junit-demo");
    }
}
