package dev.jobbot.ai.scoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class ProfileFileTest {

    @TempDir
    Path directory;

    @Test
    void readsEveryFieldOfTheProfile() {
        var file = write("""
                headline: Java developer
                experience-years: 2
                skills: [Java, Spring Boot]
                languages: [English B2]
                location: Lviv or remote
                looking-for: [backend work]
                deal-breakers: [gambling]
                """);

        var profile = new ProfileFile(file).profile();

        assertThat(profile).contains(new Profile("Java developer", 2, List.of("Java", "Spring Boot"),
                List.of("English B2"), "Lviv or remote", List.of("backend work"), List.of("gambling")));
    }

    @Test
    void onlyTheHeadlineAndTheSkillsAreRequired() {
        var file = write("headline: Java developer\nskills: [Java]\n");

        var profile = new ProfileFile(file).profile().orElseThrow();

        assertThat(profile.experienceYears()).isNull();
        assertThat(profile.languages()).isEmpty();
    }

    @Test
    void theExampleProfileInTheRepositoryIsValid() {
        assertThat(new ProfileFile(Path.of("../profile.example.yaml")).profile()).isPresent();
    }

    @Test
    void aMissingFileGivesNoProfileAndAWarning(CapturedOutput output) {
        var profile = new ProfileFile(directory.resolve("profile.yaml")).profile();

        assertThat(profile).isEmpty();
        assertThat(output).contains("WARN", "No profile");
    }

    @Test
    void anUnknownKeyIsNamedAndItsValueIsNot(CapturedOutput output) {
        var file = write("headline: Java developer\nskills: [Java]\nphone: secret-value\n");

        var error = catchThrowableOfType(IllegalStateException.class, () -> new ProfileFile(file));

        assertThat(error).hasMessageContaining("phone");
        assertThat(stackTraceOf(error)).doesNotContain("secret-value");
        assertThat(output).doesNotContain("secret-value");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "- secret-value",
            "headline: [secret-value",
            "headline: secret-value",
            "skills: [secret-value]",
            "headline: a\nskills: secret-value",
            "headline: a\nskills: [{secret-value: 1}]",
            "headline: [secret-value]\nskills: [Java]",
            "headline: a\nskills: [Java]\nexperience-years: secret-value",
            "headline: a\nheadline: secret-value\nskills: [Java]"
    })
    void aFileThatIsNotAProfileIsAnErrorThatQuotesNothing(String content) {
        var file = write(content);

        var error = catchThrowableOfType(IllegalStateException.class, () -> new ProfileFile(file));

        assertThat(error).isNotNull();
        assertThat(stackTraceOf(error)).doesNotContain("secret-value");
    }

    @Test
    void theProfileDoesNotPrintItsFields() {
        var profile = new Profile("secret-value", 1, List.of("secret-value"), List.of(), null, List.of(), List.of());

        assertThat(profile.toString()).doesNotContain("secret-value");
    }

    private Path write(String content) {
        try {
            return Files.writeString(directory.resolve("profile.yaml"), content);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static String stackTraceOf(Throwable error) {
        var text = new StringWriter();
        error.printStackTrace(new PrintWriter(text));
        return text.toString();
    }
}
