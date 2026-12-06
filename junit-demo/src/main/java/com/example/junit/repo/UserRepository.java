package com.example.junit.repo;

import com.example.junit.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    @Query("select count(u) from User u where u.age >= :age")
    long countByAgeAtLeast(@Param("age") int age);
}
