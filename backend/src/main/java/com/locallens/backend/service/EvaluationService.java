package com.locallens.backend.service;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import jakarta.annotation.PreDestroy;

@Service
public class EvaluationService {

    @Autowired
    private AiService aiService;

    @Autowired
    private IncidentPolicy incidentPolicy;

    // pause between AI calls so a free API plan is not rate-limited
    private static final long PAUSE_MS = 2000;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private volatile Map<String, Object> aiState = state("idle", 0, 0, null, null, null);
    private volatile String aiStartedAt;

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }

    // ============================================================
    // MERGING: instant, needs no AI
    // ============================================================
    public Map<String, Object> merging() throws IOException {
        MergeEvaluator.Data data = MergeEvaluator.load(
            new ClassPathResource("evaluation/merge-reports.csv").getInputStream());

        Map<String, Object> result = MergeEvaluator.evaluate(data, new SimilarityService(), incidentPolicy);
        result.put("sweep", MergeEvaluator.sweep(data, incidentPolicy, 0.45, 0.40, 0.35, 0.30, 0.25, 0.20));
        result.put("productionThreshold", SimilarityService.THRESHOLD);
        result.put("minSharedWords", SimilarityService.MIN_SHARED_WORDS);
        return result;
    }

    // ============================================================
    // AI LABELS: runs in the background (it makes real AI calls and takes a few minutes)
    // ============================================================
    public synchronized Map<String, Object> startAi(int limit) throws IOException {
        if ("running".equals(aiState.get("status"))) return aiState;

        List<AiEvaluator.Sample> all = AiEvaluator.load(
            new ClassPathResource("evaluation/ai-reports.csv").getInputStream());

        // a smaller run takes evenly spaced samples, so every category and the fake reports are still included
        int count = limit <= 0 ? all.size() : Math.min(limit, all.size());
        List<AiEvaluator.Sample> samples = new ArrayList<>();
        for (int i = 0; i < count; i++) samples.add(all.get(i * all.size() / count));

        aiStartedAt = LocalDateTime.now().toString();
        aiState = state("running", 0, samples.size(), aiStartedAt, null, null);
        executor.submit(() -> runAi(samples));
        return aiState;
    }

    public Map<String, Object> aiStatus() {
        return aiState;
    }

    private void runAi(List<AiEvaluator.Sample> samples) {
        try {
            List<AiEvaluator.Prediction> predictions = new ArrayList<>();

            for (int i = 0; i < samples.size(); i++) {
                AiEvaluator.Sample s = samples.get(i);

                String credibility = aiService.checkCredibility(s.text(), s.category());
                pause();

                String severity = null;
                String persistence = null;
                if ("genuine".equals(s.credibility())) {   // severity and persistence are judged for genuine reports
                    severity = aiService.getSeverity(s.text(), s.category());
                    pause();
                    persistence = aiService.getPersistence(s.text(), s.category());
                    pause();
                }

                predictions.add(new AiEvaluator.Prediction(credibility, severity, persistence));
                aiState = state("running", i + 1, samples.size(), aiStartedAt, null, null);
            }

            Map<String, Object> result = AiEvaluator.score(samples, predictions);
            aiState = state("done", samples.size(), samples.size(), aiStartedAt, LocalDateTime.now().toString(), result);

        } catch (Exception e) {
            Map<String, Object> failed = state("error", 0, samples.size(), aiStartedAt, LocalDateTime.now().toString(), null);
            failed.put("error", e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            aiState = failed;
        }
    }

    private void pause() {
        try {
            Thread.sleep(PAUSE_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static Map<String, Object> state(String status, int done, int total,
                                             String startedAt, String finishedAt, Map<String, Object> result) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("status", status);
        m.put("done", done);
        m.put("total", total);
        m.put("startedAt", startedAt);
        m.put("finishedAt", finishedAt);
        m.put("result", result);
        return m;
    }
}