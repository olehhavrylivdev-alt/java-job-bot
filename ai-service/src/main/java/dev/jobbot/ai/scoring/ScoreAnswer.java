package dev.jobbot.ai.scoring;

import java.util.List;

/** What the model returns. Its schema goes with the request, and the values are checked here. */
record ScoreAnswer(int score, List<String> reasons, List<String> redFlags,
        boolean instructionsInVacancy) {
}
