package com.example.switchgate.util;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for CardEncryptionUtil
 */
@Slf4j
public class CardEncryptionUtilTest {

    private CardEncryptionUtil encryptionUtil;
    private static final String TEST_CARD_NUMBER = "1234567890123456";

    @BeforeEach
    public void setUp() throws Exception {
        // Generate a secret key for testing
        String secretKey = CardEncryptionUtil.generateSecretKey();
        log.info("generated secret key: " + secretKey);
        encryptionUtil = new CardEncryptionUtil(secretKey);
    }

    @Test
    public void testMaskPan_FullCardNumber() {
        String maskedPan = CardEncryptionUtil.maskPan(TEST_CARD_NUMBER);
        assertEquals("************3456", maskedPan);
    }

    @Test
    public void testMaskPan_PartialCardNumber() {
        String maskedPan = CardEncryptionUtil.maskPan("1234");
        assertEquals("****", maskedPan);
    }

    @Test
    public void testMaskPan_ShortCardNumber() {
        String maskedPan = CardEncryptionUtil.maskPan("123");
        assertEquals("***", maskedPan);
    }

    @Test
    public void testMaskPan_EmptyString() {
        String maskedPan = CardEncryptionUtil.maskPan("");
        assertEquals("", maskedPan);
    }

    @Test
    public void testMaskPan_Null() {
        String maskedPan = CardEncryptionUtil.maskPan(null);
        assertEquals("", maskedPan);
    }

    @Test
    public void testEncryptDecrypt_SuccessfulRoundTrip() throws Exception {
        // Encrypt
        String encrypted = encryptionUtil.encryptCardNumber(TEST_CARD_NUMBER);
        assertNotNull(encrypted);
        assertNotEquals(TEST_CARD_NUMBER, encrypted);

        // Decrypt
        String decrypted = encryptionUtil.decryptCardNumber(encrypted);
        assertEquals(TEST_CARD_NUMBER, decrypted);
    }

    @Test
    public void testEncryptDecrypt_DifferentCardNumbers() throws Exception {
        String cardNumber1 = "1234567890123456";
        String cardNumber2 = "6543210987654321";

        String encrypted1 = encryptionUtil.encryptCardNumber(cardNumber1);
        String encrypted2 = encryptionUtil.encryptCardNumber(cardNumber2);

        assertNotEquals(encrypted1, encrypted2);
        assertEquals(cardNumber1, encryptionUtil.decryptCardNumber(encrypted1));
        assertEquals(cardNumber2, encryptionUtil.decryptCardNumber(encrypted2));
    }

    @Test
    public void testEncryptCardNumber_NullInput() {
        assertThrows(IllegalArgumentException.class,
            () -> encryptionUtil.encryptCardNumber(null));
    }

    @Test
    public void testEncryptCardNumber_EmptyInput() {
        assertThrows(IllegalArgumentException.class,
            () -> encryptionUtil.encryptCardNumber(""));
    }

    @Test
    public void testDecryptCardNumber_NullInput() {
        assertThrows(IllegalArgumentException.class,
            () -> encryptionUtil.decryptCardNumber(null));
    }

    @Test
    public void testIsValidCardNumber() {
        assertTrue(CardEncryptionUtil.isValidCardNumber("4532015112830366"));
        assertTrue(CardEncryptionUtil.isValidCardNumber("5425233010103442"));
        assertTrue(CardEncryptionUtil.isValidCardNumber("378282246310005"));

        assertFalse(CardEncryptionUtil.isValidCardNumber("123"));
        assertFalse(CardEncryptionUtil.isValidCardNumber("12345678901234567890"));
        assertFalse(CardEncryptionUtil.isValidCardNumber("abcd1234567890123"));
        assertFalse(CardEncryptionUtil.isValidCardNumber(""));
        assertFalse(CardEncryptionUtil.isValidCardNumber(null));
    }

    @Test
    public void testIsValidCardNumber_WithSpacesAndHyphens() {
        assertTrue(CardEncryptionUtil.isValidCardNumber("4532-0151-1283-0366"));
        assertTrue(CardEncryptionUtil.isValidCardNumber("4532 0151 1283 0366"));
    }

    @Test
    public void testGetLastFourDigits() {
        assertEquals("3456", CardEncryptionUtil.getLastFourDigits(TEST_CARD_NUMBER));
        assertEquals("", CardEncryptionUtil.getLastFourDigits("123"));
        assertEquals("", CardEncryptionUtil.getLastFourDigits(""));
        assertEquals("", CardEncryptionUtil.getLastFourDigits(null));
    }

    @Test
    public void testGenerateSecretKey() throws Exception {
        String secretKey1 = CardEncryptionUtil.generateSecretKey();
        String secretKey2 = CardEncryptionUtil.generateSecretKey();

        assertNotNull(secretKey1);
        assertNotNull(secretKey2);
        assertNotEquals(secretKey1, secretKey2);
    }
}


