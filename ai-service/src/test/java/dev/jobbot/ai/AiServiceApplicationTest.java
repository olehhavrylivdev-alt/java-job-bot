package dev.jobbot.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.web.servlet.client.RestTestClient;

import dev.jobbot.ai.claude.ClaudeClient;
import dev.jobbot.ai.claude.ClaudeException;
import dev.jobbot.ai.claude.ClaudeRequest;

// An empty key, whatever the developer's environment holds, and an address that cannot reach Anthropic.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"jobbot.claude.api-key=", "jobbot.claude.base-url=http://127.0.0.1:1",
                "jobbot.profile-file=target/no-profile.yaml"})
@AutoConfigureRestTestClient
@ExtendWith(OutputCaptureExtension.class)
class AiServiceApplicationTest {

    @Autowired
    RestTestClient client;

    @Autowired
    ClaudeClient claudeClient;

    @Test
    void startsWithoutADatabaseAndReportsUp() {
        client.get().uri("/actuator/health").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("UP")
                .jsonPath("$.components.db").doesNotExist();
    }

    @Test
    void warnsAtStartupThatTheClaudeKeyIsMissing(CapturedOutput output) {
        assertThat(output).contains("WARN", "ANTHROPIC_API_KEY is not set");
    }

    @Test
    void startsWithoutAProfileAndSaysSo(CapturedOutput output) {
        assertThat(output).contains("WARN", "No profile file at");
    }

    // The scoring endpoint spends money and has no login.
    @Test
    void listensOnLocalhostOnly(@Value("${server.address}") String address) {
        assertThat(address).isEqualTo("127.0.0.1");
    }

    @Test
    void theClientFromTheContextRefusesToCallWithoutAKey() {
        var request = new ClaudeRequest("claude-haiku-5-5", "Answer in one word.", "Say hello.", 16);

        ClaudeException error = catchThrowableOfType(ClaudeException.class, () -> claudeClient.send(request));

        assertThat(error.reason()).isEqualTo(ClaudeException.Reason.NOT_CONFIGURED);
    }
}
