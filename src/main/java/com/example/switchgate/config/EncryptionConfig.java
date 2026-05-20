package com.example.switchgate.config;

import com.example.switchgate.util.CardEncryptionUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration for card encryption utilities
 * Initializes CardEncryptionUtil bean with encryption key from properties
 */
@Slf4j
@Configuration
public class EncryptionConfig {

    @Value("${card.encryption.key:}")
    private String encryptionKey;

    /**
     * Initialize CardEncryptionUtil bean
     * If encryption key is not provided, generates a new one (for development only)
     *
     * @return CardEncryptionUtil bean
     */
    @Bean
    @ConditionalOnMissingBean
    public CardEncryptionUtil cardEncryptionUtil() {
        try {
            if (encryptionKey == null || encryptionKey.isEmpty()) {
                log.warn("No encryption key provided. Generating a new one. " +
                        "For production, set 'card.encryption.key' in application properties.");
                encryptionKey = CardEncryptionUtil.generateSecretKey();
                log.info("Generated encryption key: {}", encryptionKey);
            }
            return new CardEncryptionUtil(encryptionKey);
        } catch (Exception e) {
            log.error("Failed to initialize CardEncryptionUtil", e);
            throw new RuntimeException("Failed to initialize encryption configuration", e);
        }
    }
}

