package dev.jobbot.ai.scoring;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

/**
 * Reads the profile once, at startup. Not through {@code spring.config.import}: an imported file could override
 * any setting of the service. No error here quotes the file, because errors end up in logs.
 */
class ProfileFile {

    private static final Logger log = LoggerFactory.getLogger(ProfileFile.class);

    private static final Set<String> KEYS = Set.of("headline", "experience-years", "skills", "languages",
            "location", "looking-for", "deal-breakers");

    private final Profile profile;

    ProfileFile(Path file) {
        if (Files.notExists(file)) {
            log.warn("No profile file at {}: vacancies cannot be scored. Copy profile.example.yaml.", file);
            profile = null;
            return;
        }
        profile = read(file);
    }

    Optional<Profile> profile() {
        return Optional.ofNullable(profile);
    }

    private static Profile read(Path file) {
        Map<?, ?> values = load(file);
        for (Object key : values.keySet()) {
            if (!KEYS.contains(String.valueOf(key))) {
                throw invalid("unknown key '" + key + "'");
            }
        }
        var profile = new Profile(text(values, "headline"), number(values, "experience-years"),
                list(values, "skills"), list(values, "languages"), text(values, "location"),
                list(values, "looking-for"), list(values, "deal-breakers"));
        if (profile.headline() == null || profile.skills().isEmpty()) {
            throw invalid("'headline' and 'skills' are required");
        }
        return profile;
    }

    private static Map<?, ?> load(Path file) {
        var options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        try (var reader = Files.newBufferedReader(file)) {
            Object document = new Yaml(new SafeConstructor(options)).load(reader);
            if (document instanceof Map<?, ?> map) {
                return map;
            }
            throw invalid("it must be a list of keys and values");
        } catch (YAMLException e) {
            // Without the cause: the parser's message quotes the line it could not read.
            throw invalid("it is not valid YAML");
        } catch (IOException e) {
            throw invalid("it cannot be read as UTF-8 text");
        }
    }

    private static String text(Map<?, ?> values, String key) {
        Object value = values.get(key);
        if (value == null || value instanceof String) {
            return (String) value;
        }
        throw invalid("'" + key + "' must be a text");
    }

    private static Integer number(Map<?, ?> values, String key) {
        Object value = values.get(key);
        if (value == null || value instanceof Integer number && number >= 0) {
            return (Integer) value;
        }
        throw invalid("'" + key + "' must be a whole number, 0 or more");
    }

    private static List<String> list(Map<?, ?> values, String key) {
        Object value = values.get(key);
        if (value == null) {
            return List.of();
        }
        if (value instanceof List<?> items && items.stream().allMatch(String.class::isInstance)) {
            return items.stream().map(String.class::cast).toList();
        }
        throw invalid("'" + key + "' must be a list of texts");
    }

    private static IllegalStateException invalid(String problem) {
        return new IllegalStateException("The profile file is invalid: " + problem);
    }
}
