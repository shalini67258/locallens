package com.locallens.backend.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// The reward rules in one place. Points are earned only when the community TRUSTS what you did:
// posting alone earns nothing, only the FIRST report of an incident can earn, and votes earn only
// when the community ends up agreeing with you.
public final class ReputationRules {

    private ReputationRules() {
    }

    // ---------- what earns points ----------
    public static final int TRUSTED_REPORT = 20;
    public static final int PHOTO_BONUS = 5;
    public static final int HIGH_PRIORITY_BONUS = 10;
    public static final int CORRECT_VOTE = 2;
    public static final int PER_COMMENT = 1;
    public static final int MAX_COMMENT_POINTS_PER_DAY = 5;

    // ---------- what loses points ----------
    public static final int REJECTED_REPORT = -10;
    public static final int SUSPICIOUS_REPORT = -3;

    // ---------- when is an incident trusted or rejected? ----------
    public static final int CONFIRMATIONS_TO_TRUST = 3;
    public static final int DENIALS_TO_REJECT = 3;

    public static boolean isTrusted(int confirmed, int denied) {
        return confirmed >= CONFIRMATIONS_TO_TRUST && confirmed > denied;
    }

    public static boolean isRejected(int confirmed, int denied) {
        return denied >= DENIALS_TO_REJECT && denied > confirmed;
    }

    // ---------- levels ----------
    public static final int[] LEVEL_POINTS = {0, 20, 60, 150, 400, 800, 1500};
    public static final String[] LEVEL_BADGES = {
        "🆕 Newcomer", "🏘️ Neighbour", "🌱 Contributor", "⭐ Active Reporter",
        "🏅 Trusted Reporter", "💎 Community Hero", "👑 Local Legend"
    };

    // ---------- perks (1-based level numbers) ----------
    public static final int MIN_LEVEL_TO_FLAG = 2;    // Neighbour
    public static final int TRUSTED_LEVEL = 5;        // Trusted Reporter

    // 0-based index into LEVEL_POINTS / LEVEL_BADGES
    public static int levelIndex(int points) {
        int idx = 0;
        for (int i = 0; i < LEVEL_POINTS.length; i++) {
            if (points >= LEVEL_POINTS[i]) idx = i;
        }
        return idx;
    }

    // what each level unlocks (only things the system really enforces)
    public static List<Map<String, Object>> perks() {
        List<Map<String, Object>> list = new ArrayList<>();
        list.add(perk(1, "Your level badge and best achievements appear next to your name on every report you post"));
        list.add(perk(MIN_LEVEL_TO_FLAG, "You can flag spam, fake or offensive reports"));
        list.add(perk(TRUSTED_LEVEL, "You can trigger twice as many emergency alert emails a day (6 instead of 3)"));
        return list;
    }

    private static Map<String, Object> perk(int level, String text) {
        Map<String, Object> m = new HashMap<>();
        m.put("level", level);
        m.put("badge", LEVEL_BADGES[level - 1]);
        m.put("from", LEVEL_POINTS[level - 1]);
        m.put("perk", text);
        return m;
    }
}