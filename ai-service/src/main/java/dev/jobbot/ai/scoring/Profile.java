package dev.jobbot.ai.scoring;

import java.util.List;

/**
 * What a vacancy is scored against. There is no field for a name, phone, email or link, so none of them is
 * sent by design. {@code experienceYears} and {@code location} may be null.
 */
record Profile(String headline, Integer experienceYears, List<String> skills, List<String> languages,
        String location, List<String> lookingFor, List<String> dealBreakers) {

    // A record prints all its fields, and this one describes a person.
    @Override
    public String toString() {
        return "Profile[hidden]";
    }
}
