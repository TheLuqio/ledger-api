package io.github.theluqio.ledger.idempotency;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;

/**
 * Remembers which transfer each idempotency key created. The key is saved in the same
 * transaction as the transfer, so a failed request leaves no key behind and can be retried.
 */
@Service
public class IdempotencyService {

    private static final int MAX_KEY_LENGTH = 255;

    private final JdbcTemplate jdbc;
    private final JsonMapper json;

    IdempotencyService(JdbcTemplate jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /**
     * Claims a key for a request. If another transaction is using the same key, the INSERT
     * waits until that one ends, so two identical requests can never both go ahead.
     *
     * @return the transfer made by an earlier identical request, or empty if this is the first
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<UUID> claim(String key, String operation, Object request) {
        if (key == null || key.isBlank() || key.length() > MAX_KEY_LENGTH) {
            throw new InvalidIdempotencyKeyException();
        }
        String hash = hash(operation, request);
        int inserted = jdbc.update("""
                INSERT INTO idempotency_keys (idempotency_key, request_hash) VALUES (?, ?)
                ON CONFLICT DO NOTHING""", key, hash);
        if (inserted == 1) {
            return Optional.empty();
        }
        var saved = jdbc.queryForObject(
                "SELECT request_hash, transfer_id FROM idempotency_keys WHERE idempotency_key = ?",
                (row, n) -> new SavedKey(row.getString(1), row.getObject(2, UUID.class)), key);
        if (!saved.requestHash().equals(hash)) {
            throw new IdempotencyKeyReusedException();
        }
        return Optional.of(saved.transferId());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void complete(String key, UUID transferId) {
        jdbc.update("UPDATE idempotency_keys SET transfer_id = ? WHERE idempotency_key = ?", transferId, key);
    }

    private String hash(String operation, Object request) {
        String content = operation + "\n" + json.writeValueAsString(request);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is always available", ex);
        }
    }

    private record SavedKey(String requestHash, UUID transferId) {
    }
}
