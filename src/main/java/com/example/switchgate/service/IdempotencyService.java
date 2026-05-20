package com.example.switchgate.service;

import com.example.switchgate.dto.AuthorizeResponse;
import com.example.switchgate.entity.IdempotencyRecord;
import com.example.switchgate.entity.TransactionStatus;
import com.example.switchgate.repository.IdempotencyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.Optional;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class IdempotencyService {

    private final IdempotencyRepository idempotencyRepository;
    private final ObjectMapper objectMapper;

    public Optional<AuthorizeResponse> getCachedResponse(String key) {
        return idempotencyRepository.findById(key)
                .map(record -> {
                    log.info("Cache hit for key: {}", key);
                    try {
                        return objectMapper.readValue(record.getCachedResponseJson(), AuthorizeResponse.class);
                    } catch (Exception e) {
                        log.error("Failed to deserialize cached response for key: {}", key, e);
                        return null;
                    }
                });
    }

    public void storeResponse(String idempotencyKey, UUID transactionId, TransactionStatus status, AuthorizeResponse response) {
        try {
            String json = objectMapper.writeValueAsString(response);

            IdempotencyRecord record = IdempotencyRecord.builder()
                    .idempotencyKey(idempotencyKey)
                    .cachedResponseJson(json)
                    .transactionId(transactionId)
                    .cachedStatus(status.name())
                    .build();

            idempotencyRepository.save(record);
            log.info("Idempotency record stored for key={}, txId={}", idempotencyKey, transactionId);
        } catch (Exception e) {
            log.error("Failed to store record for key={}" +  "Transaction {} succeeded but replay protection not cached.", idempotencyKey, transactionId, e);
        }

    }
}
