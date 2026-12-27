package dev.jobbot.ai.scoring;

import java.util.List;

record ScoreResult(int score, boolean fit, List<String> reasons, List<String> redFlags) {
}
