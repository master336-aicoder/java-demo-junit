package com.example.junit.springboot;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/** @JdbcTest: only JdbcTemplate + embedded database, no JPA / no service layer. */
@JdbcTest
class JdbcSliceTest {

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void jdbcTemplateRoundTrip() {
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS jdbc_sample (id INT PRIMARY KEY, label VARCHAR(64))");
        jdbcTemplate.update("INSERT INTO jdbc_sample (id, label) VALUES (?, ?)", 1, "one");

        String label = jdbcTemplate.queryForObject(
                "SELECT label FROM jdbc_sample WHERE id = ?", String.class, 1);

        assertThat(label).isEqualTo("one");
    }
}
