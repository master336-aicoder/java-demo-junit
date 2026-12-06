package com.example.junit.springboot;

import com.example.junit.web.UserDto;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import org.springframework.boot.test.json.JacksonTester;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

/** @JsonTest + JacksonTester: serialization contract without a web server. */
@JsonTest
class JsonSliceTest {

    @Autowired
    JacksonTester<UserDto> json;

    @Test
    void serializesToExpectedJson() throws IOException {
        UserDto dto = new UserDto(7L, "Alice", "alice@example.com", 20);

        assertThat(json.write(dto)).isEqualToJson(
                "{\"id\":7,\"name\":\"Alice\",\"email\":\"alice@example.com\",\"age\":20}");
    }

    @Test
    void jsonPathStyleAssertions() throws IOException {
        var content = json.write(new UserDto(7L, "Alice", "a@b.com", 20));

        assertThat(content).hasJsonPathStringValue("@.name");
        assertThat(content).extractingJsonPathStringValue("@.name").isEqualTo("Alice");
        assertThat(content).extractingJsonPathNumberValue("@.age").isEqualTo(20);
    }

    @Test
    void deserializesFromJson() throws IOException {
        UserDto dto = json.parseObject(
                "{\"id\":7,\"name\":\"Alice\",\"email\":\"a@b.com\",\"age\":20}");

        assertThat(dto.name()).isEqualTo("Alice");
        assertThat(dto.age()).isEqualTo(20);
        assertThat(dto.id()).isEqualTo(7L);
    }
}
