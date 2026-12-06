package com.example.junit.web;

import com.example.junit.domain.User;

/** JSON contract used by @JsonTest and by the controller. */
public record UserDto(Long id, String name, String email, int age) {

    public static UserDto from(User user) {
        return new UserDto(user.getId(), user.getName(), user.getEmail(), user.getAge());
    }
}
