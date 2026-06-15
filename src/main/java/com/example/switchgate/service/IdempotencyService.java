package com.example.switchgate.service;

import com.example.switchgate.dto.AuthorizeResponse;
import com.example.switchgate.repository.TransactionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;

@Service
@Slf4j
@RequiredArgsConstructor
public class IdempotencyService {

    private static final String KEY_PREFIX = "idempotency:";

    private final TransactionRepository transactionRepository;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${idempotency.cache.ttl-hours:24}")
    private int ttlHours;

    public Optional<AuthorizeResponse> getCachedResponse(String idempotencyKey) {
        String key = KEY_PREFIX + idempotencyKey;

        String cached = redisTemplate.opsForValue().get(key);
        if (cached != null) {
            log.info("Idempotency hit for key: {} (Redis)", idempotencyKey);
            return deserialize(cached);
        }

        return transactionRepository.findByIdempotencyKey(idempotencyKey)
                .map(tx -> {
                    log.info("Idempotency hit for key: {} (DB)", idempotencyKey);
                    AuthorizeResponse response = AuthorizeResponse.builder()
                            .transactionId(tx.getId().toString())
                            .status(tx.getStatus())
                            .reservationId(tx.getLedgerReservationId())
                            .maskedPan(tx.getMaskedPan())
                            .amount(tx.getAmount())
                            .currency(tx.getCurrency())
                            .build();
                    cacheResponse(idempotencyKey, response);
                    return response;
                });
    }

    public boolean isDuplicate(String idempotencyKey) {
        String key = KEY_PREFIX + idempotencyKey;
        if (Boolean.TRUE.equals(redisTemplate.hasKey(key))) {
            return true;
        }
        return transactionRepository.findByIdempotencyKey(idempotencyKey).isPresent();
    }

    public void cacheResponse(String idempotencyKey, AuthorizeResponse response) {
        serialize(response).ifPresent(json ->
                redisTemplate.opsForValue().set(
                        KEY_PREFIX + idempotencyKey,
                        json,
                        Duration.ofHours(ttlHours)
                )
        );
    }

    private Optional<String> serialize(AuthorizeResponse response) {
        try {
            return Optional.of(objectMapper.writeValueAsString(response));
        } catch (Exception e) {
            log.error("Failed to serialize AuthorizeResponse for Redis", e);
            return Optional.empty();
        }
    }

    private Optional<AuthorizeResponse> deserialize(String json) {
        try {
            return Optional.of(objectMapper.readValue(json, AuthorizeResponse.class));
        } catch (Exception e) {
            log.error("Failed to deserialize AuthorizeResponse from Redis", e);
            return Optional.empty();
        }
    }
}
