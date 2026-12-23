package io.github.theluqio.ledger.fraud;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FraudService {

    private final List<FraudRule> rules;
    private final FraudProperties properties;
    private final NamedParameterJdbcTemplate jdbc;

    FraudService(List<FraudRule> rules, FraudProperties properties, NamedParameterJdbcTemplate jdbc) {
        this.rules = rules;
        this.properties = properties;
        this.jdbc = jdbc;
    }

    /**
     * Applies every rule. Call it while the paying account is locked: otherwise transfers
     * sent at the same moment would not see each other and could slip past the limits.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<FraudFlag> check(TransferAttempt attempt) {
        if (!properties.enabled()) {
            return List.of();
        }
        return rules.stream().map(rule -> rule.check(attempt)).flatMap(Optional::stream).toList();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void save(UUID transferId, List<FraudFlag> flags) {
        for (FraudFlag flag : flags) {
            jdbc.update("INSERT INTO fraud_flags (transfer_id, rule, detail) VALUES (:id, :rule, :detail)",
                    Map.of("id", transferId, "rule", flag.rule(), "detail", flag.detail()));
        }
    }

    /** Loads the flags of many transfers with one query. */
    @Transactional(readOnly = true)
    public Map<UUID, List<FraudFlag>> findByTransfers(Collection<UUID> transferIds) {
        Map<UUID, List<FraudFlag>> flags = new HashMap<>();
        if (!transferIds.isEmpty()) {
            jdbc.query("""
                    SELECT transfer_id, rule, detail FROM fraud_flags
                    WHERE transfer_id IN (:ids) ORDER BY rule""", Map.of("ids", transferIds), row -> {
                flags.computeIfAbsent(row.getObject("transfer_id", UUID.class), id -> new ArrayList<>())
                        .add(new FraudFlag(row.getString("rule"), row.getString("detail")));
            });
        }
        return flags;
    }
}
