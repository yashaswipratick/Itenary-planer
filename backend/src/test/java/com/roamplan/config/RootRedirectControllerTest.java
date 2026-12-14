package com.roamplan.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class RootRedirectControllerTest {

    @Test
    void redirectsRootToTheWebsite() {
        var response = new RootRedirectController(" " + com.roamplan.TestConstants.SITE_URL + " ").root();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FOUND);
        assertThat(response.getHeaders().getLocation()).hasToString(com.roamplan.TestConstants.SITE_URL);
    }

    @Test
    void rejectsRelativeOrNonHttpUrls() {
        for (String bad : new String[] {"/app/", "javascript:alert(1)", "ftp://example.com/", "https://"}) {
            assertThatThrownBy(() -> new RootRedirectController(bad))
                    .as(bad).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void notConfiguredMeansNoRedirect() {
        assertThat(new RootRedirectController("").root().getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(new RootRedirectController(null).root().getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
