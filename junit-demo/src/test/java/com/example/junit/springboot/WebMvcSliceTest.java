package com.example.junit.springboot;

import com.example.junit.domain.User;
import com.example.junit.service.UserNotFoundException;
import com.example.junit.service.UserService;
import com.example.junit.web.CreateUserRequest;
import com.example.junit.web.UserController;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserController.class)
class WebMvcSliceTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @MockitoBean
    UserService userService;

    @Test
    void getReturnsJsonDocument() throws Exception {
        when(userService.requireById(7L)).thenReturn(
                new User("Alice", "alice@example.com", 20,
                        Instant.parse("2026-01-01T00:00:00Z")));

        mockMvc.perform(get("/api/users/7").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.name").value("Alice"))
                .andExpect(jsonPath("$.email").value("alice@example.com"))
                .andExpect(jsonPath("$.age").value(20));
    }

    @Test
    void postCreatesUser() throws Exception {
        when(userService.register("Bob", "bob@example.com", 30))
                .thenReturn(new User("Bob", "bob@example.com", 30, Instant.now()));

        mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateUserRequest("Bob", "bob@example.com", 30))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Bob"));
    }

    @Test
    void controllerAdviceMapsDomainExceptionTo404() throws Exception {
        when(userService.requireById(404L))
                .thenThrow(new UserNotFoundException("id=404"));

        mockMvc.perform(get("/api/users/404"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("id=404"));
    }

    @Test
    void healthEndpointDoesNotNeedTheService() throws Exception {
        mockMvc.perform(get("/api/users/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }
}
