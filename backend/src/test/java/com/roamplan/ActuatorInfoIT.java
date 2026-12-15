package com.roamplan;

import static com.roamplan.TestConstants.DEPLOY_BRANCH;
import static com.roamplan.TestConstants.DEPLOY_COMMIT;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;

/** /actuator/info tells anyone which commit is running, so a deploy can be checked from outside. */
class ActuatorInfoIT extends IntegrationTest {

    @DynamicPropertySource
    static void deploy(DynamicPropertyRegistry registry) {
        registry.add("RENDER_GIT_COMMIT", () -> DEPLOY_COMMIT);
        registry.add("RENDER_GIT_BRANCH", () -> DEPLOY_BRANCH);
    }

    @Test
    void showsTheDeployedCommitWithoutSignIn() {
        Response r = get("/actuator/info");
        assertThat(r.status()).isEqualTo(200);
        JsonNode app = r.body().path("app");
        assertThat(app.path("commit").asString()).isEqualTo(DEPLOY_COMMIT);
        assertThat(app.path("branch").asString()).isEqualTo(DEPLOY_BRANCH);
    }
}
