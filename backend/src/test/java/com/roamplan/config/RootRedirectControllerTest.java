package com.roamplan.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class RootRedirectControllerTest {

    @Test
    void redirectsRootToTheWebsite() {
        var response = new RootRedirectController(" https://example.github.io/Itenary-planer/ ").root();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FOUND);
        assertThat(response.getHeaders().getLocation()).hasToString("https://example.github.io/Itenary-planer/");
    }

    @Test
    void rejectsMissingOrRelativeOrNonHttpUrls() {
        for (String bad : new String[] {"", "/Itenary-planer/", "javascript:alert(1)", "ftp://example.com/", "https://"}) {
            assertThatThrownBy(() -> new RootRedirectController(bad))
                    .as(bad).isInstanceOf(IllegalArgumentException.class);
        }
    }
}
