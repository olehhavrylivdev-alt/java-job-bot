package dev.jobbot.ai.scoring;

import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class ScoringConfiguration {

    @Bean
    ProfileFile profileFile(@Value("${jobbot.profile-file}") Path file) {
        return new ProfileFile(file);
    }
}
