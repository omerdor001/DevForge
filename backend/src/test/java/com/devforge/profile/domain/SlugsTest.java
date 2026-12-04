package com.devforge.profile.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SlugsTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Spring Boot|spring-boot",
            "  spring   BOOT |spring-boot",
            "C#|csharp",
            "C++|cpp",
            "Node.js|nodejs",
            "NodeJS|nodejs",
            ".NET|net",
            "ASP.NET Core|aspnet-core",
            "Élixir|elixir",
            "!!!|''",
    })
    void normalisesTechnologyNames(String name, String expected) {
        assertThat(Slugs.of(name)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"''", "' '"})
    void blankNamesHaveNoSlug(String name) {
        assertThat(Slugs.of(name)).isEmpty();
        assertThat(Slugs.of(null)).isEmpty();
    }

    @org.junit.jupiter.api.Test
    void capsLengthWithoutTrailingDash() {
        String slug = Slugs.of("a".repeat(47) + " bcd");
        assertThat(slug).hasSizeLessThanOrEqualTo(Slugs.MAX_LENGTH).doesNotEndWith("-");
    }
}
