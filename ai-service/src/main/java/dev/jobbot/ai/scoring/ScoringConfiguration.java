package dev.jobbot.ai.scoring;

import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import dev.jobbot.ai.claude.ClaudeClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ScoringProperties.class)
class ScoringConfiguration {

    @Bean
    ProfileFile profileFile(@Value("${jobbot.profile-file}") Path file) {
        return new ProfileFile(file);
    }

    @Bean
    VacancyScorer vacancyScorer(ClaudeClient claude, ProfileFile profileFile, ScoringProperties properties) {
        return new VacancyScorer(claude, profileFile.profile(), properties);
    }
}
