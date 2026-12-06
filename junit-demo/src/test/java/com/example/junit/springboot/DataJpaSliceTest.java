package com.example.junit.springboot;

import com.example.junit.domain.User;
import com.example.junit.repo.UserRepository;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.test.context.jdbc.Sql;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** @DataJpaTest: transactional + rollback + embedded DB + TestEntityManager + @Sql. */
@DataJpaTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class DataJpaSliceTest {

    @Autowired
    TestEntityManager entityManager;

    @Autowired
    UserRepository userRepository;

    @Test
    @Order(1)
    void insertIsVisibleInsideItsOwnTransaction() {
        User saved = entityManager.persistAndFlush(
                new User("Alice", "alice@example.com", 20, Instant.now()));

        assertThat(saved.getId()).isNotNull();
        assertThat(userRepository.findByEmail("alice@example.com")).isPresent();
        assertThat(userRepository.count()).isEqualTo(1);
    }

    @Test
    @Order(2)
    void previousTestWasRolledBackAutomatically() {
        assertThat(userRepository.count()).isZero();
    }

    @Test
    @Order(3)
    void derivedQueryAndJpqlQueryBothWork() {
        entityManager.persistAndFlush(new User("Young", "young@example.com", 10, Instant.now()));
        entityManager.persistAndFlush(new User("Adult", "adult@example.com", 30, Instant.now()));

        assertThat(userRepository.findByEmail("adult@example.com")).isPresent();
        assertThat(userRepository.countByAgeAtLeast(18)).isEqualTo(1);
    }

    @Test
    @Order(4)
    @Sql("/sql/users.sql")
    void sqlScriptLoadsRowsInsideTheTestTransaction() {
        assertThat(userRepository.findByEmail("sql@example.com")).isPresent();
        assertThat(userRepository.countByAgeAtLeast(40)).isEqualTo(1);
    }
}
