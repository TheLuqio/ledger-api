package io.github.theluqio.ledger.fraud;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Reads what an account has sent before. */
@Component
class TransferHistory {

    private final JdbcTemplate jdbc;

    TransferHistory(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Counts every attempt, including held and rejected ones. */
    long countSentSince(UUID accountId, Instant since) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM transfers WHERE from_account_id = ? AND created_at > ?",
                Long.class, accountId, Timestamp.from(since));
    }

    CompletedTransfers completedBy(UUID accountId) {
        return jdbc.queryForObject("""
                SELECT count(*), coalesce(sum(amount_minor), 0) FROM transfers
                WHERE from_account_id = ? AND status = 'COMPLETED'""",
                (row, n) -> new CompletedTransfers(row.getLong(1), row.getBigDecimal(2)), accountId);
    }

    record CompletedTransfers(long count, BigDecimal totalMinor) {
    }
}
