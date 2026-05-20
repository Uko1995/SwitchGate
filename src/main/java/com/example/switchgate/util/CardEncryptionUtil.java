package com.example.switchgate.util;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.util.Base64;

/**
 * Utility class for card number operation (masking, encryption, decryption)
 * Uses AES-256 encryption for sensitive card data
 */
@SuppressWarnings("unused")
public class CardEncryptionUtil {
    private static final String ALGORITHM = "AES";
    private static final int KEY_SIZE = 256;
    private static final String CIPHER_INSTANCE = "AES";

    private final SecretKey secretKey;

    /**
     * Initialize with a specific secret key (from config)
     * @param encodedKey Base64 encoded secret key
     */
    public CardEncryptionUtil(String encodedKey) {
        byte[] decodedKey = Base64.getDecoder().decode(encodedKey);
        this.secretKey = new SecretKeySpec(decodedKey, 0, decodedKey.length, ALGORITHM);
    }

    /**
     * Initialize with a SecretKey
     * @param secretKey The secret key for encryption/decryption
     */
    public CardEncryptionUtil(SecretKey secretKey) {
        this.secretKey = secretKey;
    }

    /**
     * Mask PAN - shows only the last 4 digits, rest replaced with asterisks
     * Example: "1234567890123456" -> "************3456"
     *
     * @param pan The full PAN (card number)
     * @return Masked PAN with only last 4 digits visible
     */
    public static String maskPan(String pan) {
        if (pan == null || pan.isEmpty()) {
            return "";
        }

        if (pan.length() < 4) {
            return "*".repeat(pan.length());
        }

        int maskLength = pan.length() - 4;
        String lastFourDigits = pan.substring(pan.length() - 4);
        return "*".repeat(maskLength) + lastFourDigits;
    }

    /**
     * Encrypt card number using AES
     *
     * @param cardNumber The card number to encrypt
     * @return Base64 encoded encrypted card number
     * @throws Exception if encryption fails
     */
    public String encryptCardNumber(String cardNumber) throws Exception {
        if (cardNumber == null || cardNumber.isEmpty()) {
            throw new IllegalArgumentException("Card number cannot be null or empty");
        }

        Cipher cipher = Cipher.getInstance(CIPHER_INSTANCE);
        cipher.init(Cipher.ENCRYPT_MODE, secretKey);

        byte[] encryptedData = cipher.doFinal(cardNumber.getBytes());
        return Base64.getEncoder().encodeToString(encryptedData);
    }

    /**
     * Decrypt card number using AES
     *
     * @param encryptedCardNumber Base64 encoded encrypted card number
     * @return Decrypted card number
     * @throws Exception if decryption fails
     */
    public String decryptCardNumber(String encryptedCardNumber) throws Exception {
        if (encryptedCardNumber == null || encryptedCardNumber.isEmpty()) {
            throw new IllegalArgumentException("Encrypted card number cannot be null or empty");
        }

        Cipher cipher = Cipher.getInstance(CIPHER_INSTANCE);
        cipher.init(Cipher.DECRYPT_MODE, secretKey);

        byte[] decodedData = Base64.getDecoder().decode(encryptedCardNumber);
        byte[] decryptedData = cipher.doFinal(decodedData);
        return new String(decryptedData);
    }

    /**
     * Generate a secure random secret key for AES-256
     * Use this to generate a key during initialization
     *
     * @return Base64 encoded secret key
     * @throws Exception if key generation fails
     */
    public static String generateSecretKey() throws Exception {
        KeyGenerator keyGenerator = KeyGenerator.getInstance(ALGORITHM);
        keyGenerator.init(KEY_SIZE);
        SecretKey secretKey = keyGenerator.generateKey();
        return Base64.getEncoder().encodeToString(secretKey.getEncoded());
    }

    /**
     * Validate if a string is a valid card number (basic format check)
     *
     * @param cardNumber Card number to validate
     * @return true if card number contains only digits and is between 13-19 characters
     */
    public static boolean isValidCardNumber(String cardNumber) {
        if (cardNumber == null || cardNumber.isEmpty()) {
            return false;
        }

        // Remove spaces and hyphens
        String cleanCardNumber = cardNumber.replaceAll("[\\s-]", "");

        // Check if only digits and length is between 13-19
        return cleanCardNumber.matches("\\d{13,19}");
    }

    /**
     * Get last 4 digits of card number
     *
     * @param cardNumber Card number
     * @return Last 4 digits or empty string if card number is too short
     */
    public static String getLastFourDigits(String cardNumber) {
        if (cardNumber == null || cardNumber.length() < 4) {
            return "";
        }
        return cardNumber.substring(cardNumber.length() - 4);
    }
}



