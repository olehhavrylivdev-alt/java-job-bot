package dev.jobbot.ai.prompt;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import org.springframework.core.io.ClassPathResource;

/** Prompts are files under {@code prompts/}, one per version, so that two versions can be compared. */
public final class Prompts {

    private Prompts() {
    }

    public static String load(String name) {
        try {
            return new ClassPathResource("prompts/" + name + ".md").getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the prompt " + name, e);
        }
    }
}
