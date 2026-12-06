package com.example.junit.service;

import com.example.junit.domain.User;
import com.example.junit.repo.UserRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final Clock clock;

    // Constructor injection: explicit dependencies, trivial to unit-test with Mockito.
    public UserService(UserRepository userRepository, Clock clock) {
        this.userRepository = userRepository;
        this.clock = clock;
    }

    public User register(String name, String email, int age) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name is required");
        }
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("email is required");
        }
        if (age < 0) {
            throw new IllegalArgumentException("age must be >= 0");
        }
        if (userRepository.findByEmail(email).isPresent()) {
            throw new IllegalStateException("email already registered: " + email);
        }
        return userRepository.save(new User(name, email, age, clock.instant()));
    }

    public User requireById(long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException("id=" + id));
    }

    public User requireByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new UserNotFoundException("email=" + email));
    }

    public long countAdults() {
        return userRepository.countByAgeAtLeast(18);
    }

    public boolean isAdult(User user) {
        return user.getAge() >= 18;
    }
}
