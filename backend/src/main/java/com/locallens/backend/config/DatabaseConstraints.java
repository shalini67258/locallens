package com.locallens.backend.config;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.locallens.backend.service.VoteService;

// Database-level rules, so even two requests at the same instant cannot break them:
//  - one confirm-or-deny vote per member per report, and one upvote per member per report
//  - one comment per member per report
// The table names are looked up from the database itself, so this works with whatever names Hibernate created.
@Component
public class DatabaseConstraints implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DatabaseConstraints.class);

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private VoteService voteService;

    @Override
    public void run(ApplicationArguments args) {
        String votes = findTable("'post_id', 'user_email', 'action'", 3);
        if (votes != null) {
            createIndex("uq_vote_verdict", votes, "(post_id, user_email) WHERE action IN ('confirm', 'deny')");
            createIndex("uq_vote_upvote", votes, "(post_id, user_email) WHERE action = 'upvote'");
        } else {
            log.warn("Vote table not found: vote constraints were not created");
        }

        String comments = findTable("'post_id', 'commented_by', 'text'", 3);
        if (comments != null) {
            createIndex("uq_comment_one_per_member", comments, "(post_id, commented_by)");
        } else {
            log.warn("Comment table not found: comment constraint was not created");
        }

        try {
            int fixed = voteService.recountAll();
            if (fixed > 0) log.warn("Vote counters repaired on {} report(s)", fixed);
        } catch (Exception e) {
            log.warn("Vote counters could not be checked: {}", e.getMessage());
        }
    }

    private String findTable(String columnList, int expected) {
        String sql = "SELECT table_name FROM information_schema.columns WHERE table_schema = current_schema() "
            + "GROUP BY table_name HAVING COUNT(*) FILTER (WHERE column_name IN (" + columnList + ")) = " + expected;
        List<String> tables = jdbc.queryForList(sql, String.class);
        return tables.isEmpty() ? null : tables.get(0);
    }

    private void createIndex(String name, String table, String definition) {
        if (!table.matches("[a-z_][a-z0-9_]*")) {
            log.warn("Unexpected table name, constraint {} skipped", name);
            return;
        }
        try {
            jdbc.execute("CREATE UNIQUE INDEX IF NOT EXISTS " + name + " ON " + table + " " + definition);
            log.info("Database constraint ready: {}", name);
        } catch (Exception e) {
            log.warn("Could not create constraint {} (do duplicate rows already exist?): {}", name, e.getMessage());
        }
    }
}