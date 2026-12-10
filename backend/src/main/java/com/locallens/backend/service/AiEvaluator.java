package com.locallens.backend.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Measures how well the AI labels agree with labels written by a person.
//
// CSV columns:  category,credibility,severity,persistence,text
//   credibility = genuine or fake;  severity = High/Medium/Low;  persistence = Momentary/Short/Ongoing
//   (severity and persistence are left empty for fake reports)
public final class AiEvaluator {

    private AiEvaluator() {
    }

    public record Sample(String category, String credibility, String severity, String persistence, String text) {
    }

    public record Prediction(String credibility, String severity, String persistence) {
    }

    private static final List<String> SEVERITY = List.of("High", "Medium", "Low");
    private static final List<String> PERSISTENCE = List.of("Momentary", "Short", "Ongoing");

    public static List<Sample> load(InputStream in) throws IOException {
        List<Sample> samples = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line = reader.readLine();   // header
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) continue;
                String[] f = line.split(",", 5);
                if (f.length < 5) continue;
                samples.add(new Sample(f[0].trim(), f[1].trim(), f[2].trim(), f[3].trim(), f[4].trim()));
            }
        }
        return samples;
    }

    public static Map<String, Object> score(List<Sample> samples, List<Prediction> predictions) {
        List<Map<String, String>> disagreements = new ArrayList<>();

        // ---------- credibility: can the AI tell genuine reports from fake ones? ----------
        int fakeCaught = 0, fakeMissed = 0, falseAlarm = 0, genuineKept = 0, unanswered = 0;
        for (int i = 0; i < samples.size(); i++) {
            Sample s = samples.get(i);
            String predicted = predictedCredibility(predictions.get(i).credibility());
            boolean actuallyFake = "fake".equals(s.credibility());

            if (predicted == null) { unanswered++; continue; }
            boolean saidFake = "fake".equals(predicted);

            if (actuallyFake && saidFake) fakeCaught++;
            else if (actuallyFake) { fakeMissed++; note(disagreements, s.text(), "credibility", "fake", predictions.get(i).credibility()); }
            else if (saidFake) { falseAlarm++; note(disagreements, s.text(), "credibility", "genuine", predictions.get(i).credibility()); }
            else genuineKept++;
        }
        int answered = samples.size() - unanswered;

        Map<String, Object> credibility = new LinkedHashMap<>();
        credibility.put("samples", samples.size());
        credibility.put("answeredByAi", answered);
        credibility.put("unanswered", unanswered);
        credibility.put("fakeCaught", fakeCaught);
        credibility.put("fakeMissed", fakeMissed);
        credibility.put("falseAlarms", falseAlarm);
        credibility.put("genuineKept", genuineKept);
        credibility.put("accuracy", rate(fakeCaught + genuineKept, answered));
        credibility.put("fakePrecision", rate(fakeCaught, fakeCaught + falseAlarm));
        credibility.put("fakeRecall", rate(fakeCaught, fakeCaught + fakeMissed));

        // ---------- severity and persistence (genuine reports only) ----------
        Map<String, Object> severity = ordered(samples, predictions, true, SEVERITY, disagreements);
        Map<String, Object> persistence = ordered(samples, predictions, false, PERSISTENCE, disagreements);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("credibility", credibility);
        result.put("severity", severity);
        result.put("persistence", persistence);
        result.put("disagreements", disagreements.size() > 40 ? disagreements.subList(0, 40) : disagreements);
        return result;
    }

    // "Likely Real" -> genuine; "Suspicious" / "Less Likely" -> fake; anything else = the AI gave no answer
    private static String predictedCredibility(String aiLabel) {
        if ("Likely Real".equals(aiLabel)) return "genuine";
        if ("Suspicious".equals(aiLabel) || "Less Likely".equals(aiLabel)) return "fake";
        return null;
    }

    private static Map<String, Object> ordered(List<Sample> samples, List<Prediction> predictions,
                                               boolean isSeverity, List<String> labels,
                                               List<Map<String, String>> disagreements) {
        Map<String, Map<String, Integer>> matrix = new LinkedHashMap<>();
        for (String expected : labels) {
            Map<String, Integer> row = new LinkedHashMap<>();
            for (String predicted : labels) row.put(predicted, 0);
            matrix.put(expected, row);
        }

        int evaluated = 0, exact = 0, withinOne = 0, unanswered = 0;

        for (int i = 0; i < samples.size(); i++) {
            Sample s = samples.get(i);
            if (!"genuine".equals(s.credibility())) continue;

            String expected = isSeverity ? s.severity() : s.persistence();
            String got = isSeverity ? predictions.get(i).severity() : predictions.get(i).persistence();
            if (!labels.contains(expected)) continue;

            if (got == null || !labels.contains(got)) { unanswered++; continue; }

            evaluated++;
            matrix.get(expected).merge(got, 1, Integer::sum);
            int distance = Math.abs(labels.indexOf(expected) - labels.indexOf(got));
            if (distance == 0) exact++;
            else note(disagreements, s.text(), isSeverity ? "severity" : "persistence", expected, got);
            if (distance <= 1) withinOne++;
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("evaluated", evaluated);
        out.put("unanswered", unanswered);
        out.put("exactAccuracy", rate(exact, evaluated));
        out.put("withinOneLevel", rate(withinOne, evaluated));
        out.put("matrix", matrix);   // rows = what a person said, columns = what the AI said
        return out;
    }

    private static void note(List<Map<String, String>> list, String text, String field, String expected, String got) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("text", text);
        m.put("field", field);
        m.put("expected", expected);
        m.put("ai", got == null ? "no answer" : got);
        list.add(m);
    }

    private static double rate(int part, int whole) {
        return whole == 0 ? 0 : Math.round(1000.0 * part / whole) / 1000.0;
    }
}