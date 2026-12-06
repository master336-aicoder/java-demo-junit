package com.example.junit.mockito;

import com.example.junit.domain.User;
import com.example.junit.repo.UserRepository;
import com.example.junit.service.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MockitoShowcaseTest {

    @Mock
    UserRepository userRepository;

    @Mock
    Clock clock;

    @InjectMocks
    UserService userService;

    @Captor
    ArgumentCaptor<User> userCaptor;

    @Spy
    List<String> spyList = new ArrayList<>();

    @Test
    void registerSavesUserWithInjectedClock() {
        Instant fixed = Instant.parse("2026-01-01T00:00:00Z");
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.empty());
        when(clock.instant()).thenReturn(fixed);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        User saved = userService.register("Alice", "alice@example.com", 20);

        verify(userRepository).findByEmail("alice@example.com");
        verify(userRepository).save(userCaptor.capture());
        verifyNoMoreInteractions(userRepository);
        assertThat(saved.getName()).isEqualTo("Alice");
        assertThat(saved.getCreatedAt()).isEqualTo(fixed);
        assertThat(userCaptor.getValue().getEmail()).isEqualTo("alice@example.com");
    }

    @Test
    void duplicateEmailIsRejectedWithoutSaving() {
        User existing = new User("Old", "dup@example.com", 30, Instant.now());
        when(userRepository.findByEmail("dup@example.com")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> userService.register("New", "dup@example.com", 20))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("already registered");
        verify(userRepository, never()).save(any());
    }

    @Test
    void bddGivenWhenThenStyle() {
        given(userRepository.countByAgeAtLeast(18)).willReturn(7L);

        long adults = userService.countAdults();

        assertThat(adults).isEqualTo(7L);
        then(userRepository).should().countByAgeAtLeast(18);
    }

    @Test
    void spyKeepsRealBehaviourAndCanBeStubbed() {
        spyList.add("one");
        spyList.add("two");
        verify(spyList).add("one");
        verify(spyList, times(2)).add(anyString());
        assertThat(spyList).containsExactly("one", "two");

        doReturn(99).when(spyList).size();
        assertThat(spyList.size()).isEqualTo(99);
    }

    @Test
    @MockitoSettings(strictness = Strictness.LENIENT)
    void lenientStubbingAllowsUnusedStubs() {
        // Under the default STRICT_STUBS this unused stub would fail the test.
        when(userRepository.count()).thenReturn(0L);
        assertThat(userService).isNotNull();
    }
}
