# Card Encryption Utility Guide

## Overview
This project implements secure card number handling with:
- **PAN Masking** - Shows only last 4 digits
- **AES-256 Encryption** - Encrypts sensitive card data
- **Decryption** - Recovers original card numbers
- **Validation** - Validates card number format

## Components

### 1. CardEncryptionUtil (util/CardEncryptionUtil.java)
Core utility class for card operations.

#### Features:
- AES-256 encryption/decryption
- PAN masking
- Card number validation
- Secret key generation

### 2. EncryptionConfig (config/EncryptionConfig.java)
Spring configuration that initializes CardEncryptionUtil as a bean.

- Loads encryption key from `card.encryption.key` property
- Generates random key if not provided (development only)
- Injectable via dependency injection

## Usage Examples

### 1. PAN Masking

```java
// Static method - no dependency injection needed
String maskedPan = CardEncryptionUtil.maskPan("1234567890123456");
// Result: "************3456"

// Short card number
String maskedShort = CardEncryptionUtil.maskPan("1234");
// Result: "****"

// Empty or null
String masked = CardEncryptionUtil.maskPan("");
// Result: ""
```

### 2. Encrypt Card Number

```java
@Service
public class TransactionService {
    
    @Autowired
    private CardEncryptionUtil encryptionUtil;
    
    public void processTransaction(AuthorizeRequest request) throws Exception {
        // Encrypt the card number for storage
        String encryptedCardNumber = encryptionUtil.encryptCardNumber(request.getCardNumber());
        
        // Store encrypted card number in database
        transaction.setCardNumber(encryptedCardNumber);
        
        // Store masked PAN for display
        String maskedPan = CardEncryptionUtil.maskPan(request.getCardNumber());
        transaction.setMaskedPan(maskedPan);
    }
}
```

### 3. Decrypt Card Number

```java
@Service
public class TransactionService {
    
    @Autowired
    private CardEncryptionUtil encryptionUtil;
    
    public void refundTransaction(String transactionId) throws Exception {
        Transaction transaction = transactionRepository.findById(transactionId);
        
        // Decrypt the stored card number when needed
        String cardNumber = encryptionUtil.decryptCardNumber(
            transaction.getCardNumber()
        );
        
        // Use decrypted card number for refund processing
        processRefund(cardNumber);
    }
}
```

### 4. Validate Card Number

```java
// Static method
boolean isValid = CardEncryptionUtil.isValidCardNumber("4532015112830366");
// Result: true

boolean invalid = CardEncryptionUtil.isValidCardNumber("invalid");
// Result: false

// Accepts spaces and hyphens
boolean valid = CardEncryptionUtil.isValidCardNumber("4532-0151-1283-0366");
// Result: true
```

### 5. Get Last 4 Digits

```java
String lastFour = CardEncryptionUtil.getLastFourDigits("1234567890123456");
// Result: "3456"
```

### 6. Generate Secret Key

```java
// Generate a new encryption key (for initial setup)
String secretKey = CardEncryptionUtil.generateSecretKey();
// Result: "xK2p9w8Q5vR7nL0mJ3b1C4d6E9f2G3h5..." (Base64 encoded)

// Use this key in application.properties
// card.encryption.key=xK2p9w8Q5vR7nL0mJ3b1C4d6E9f2G3h5...
```

## Configuration

### application.properties

```properties
# Card Encryption Configuration
# Generate using CardEncryptionUtil.generateSecretKey()
card.encryption.key=YOUR_BASE64_ENCODED_SECRET_KEY_HERE
```

### Setup Instructions

1. **Generate a Secret Key** (one-time setup):
```bash
# Run this utility to generate a key
java -cp . com.example.switchgate.util.CardEncryptionUtil.generateSecretKey()
# Or run the test suite which demonstrates key generation
```

2. **Set the Key in Configuration**:
```properties
card.encryption.key=<generated-key-from-step-1>
```

3. **Use in Your Code**:
```java
@Autowired
private CardEncryptionUtil encryptionUtil;

public void storeCard(String cardNumber) throws Exception {
    String encrypted = encryptionUtil.encryptCardNumber(cardNumber);
    String masked = CardEncryptionUtil.maskPan(cardNumber);
}
```

## Database Storage

### Example: Transaction Entity

```java
@Entity
public class Transaction {
    
    @Id
    private UUID id;
    
    // Store encrypted card number
    @Column(name = "card_number")
    private String cardNumber; // This should be encrypted
    
    // Store masked PAN for display
    @Column(name = "masked_pan")
    private String maskedPan; // This is masked (readable)
    
    // Store last 4 digits for quick reference
    @Column(name = "last_four_digits")
    private String lastFourDigits; // Last 4 digits only
}
```

### Example: Service Implementation

```java
@Service
public class TransactionService {
    
    @Autowired
    private CardEncryptionUtil encryptionUtil;
    
    @Autowired
    private TransactionRepository repo;
    
    public Transaction createTransaction(AuthorizeRequest request) throws Exception {
        String cardNumber = request.getCardNumber();
        
        // Validate format
        if (!CardEncryptionUtil.isValidCardNumber(cardNumber)) {
            throw new BusinessException("Invalid card number", "INVALID_CARD", 400);
        }
        
        // Create transaction
        Transaction transaction = Transaction.builder()
            .id(UUID.randomUUID())
            .cardNumber(encryptionUtil.encryptCardNumber(cardNumber))
            .maskedPan(CardEncryptionUtil.maskPan(cardNumber))
            .lastFourDigits(CardEncryptionUtil.getLastFourDigits(cardNumber))
            .amount(request.getAmount())
            .build();
        
        return repo.save(transaction);
    }
}
```

## API Response

When responding to clients, never include encrypted or full card numbers:

```java
@GetMapping("/api/transactions/{id}")
public ResponseEntity<ApiResponse<TransactionDTO>> getTransaction(@PathVariable String id) {
    Transaction transaction = transactionService.getTransaction(id);
    
    TransactionDTO response = TransactionDTO.builder()
        .id(transaction.getId())
        .maskedPan(transaction.getMaskedPan()) // Safe to expose
        .amount(transaction.getAmount())
        .status(transaction.getStatus())
        .build();
        // Never expose transaction.getCardNumber() in responses
    
    return ResponseEntity.ok(
        ApiResponse.success(response, "Transaction retrieved")
    );
}

// Response:
{
  "success": true,
  "data": {
    "id": "uuid...",
    "maskedPan": "****3456",
    "amount": 1000.00,
    "status": "AUTHORIZED"
  }
}
```

## Security Best Practices

1. **Never log card numbers** (encrypted or plain)
   ```java
   // ❌ DON'T DO THIS
   log.info("Processing card: {}", cardNumber);
   
   // ✅ DO THIS
   log.info("Processing card ending in: {}", 
       CardEncryptionUtil.getLastFourDigits(cardNumber));
   ```

2. **Encrypt before storage**
   ```java
   // ❌ DON'T DO THIS
   transaction.setCardNumber(plainCardNumber);
   
   // ✅ DO THIS
   transaction.setCardNumber(encryptionUtil.encryptCardNumber(plainCardNumber));
   ```

3. **Never expose encrypted data to clients**
   ```java
   // Use masked PAN in responses
   response.setCardNumber(maskedPan); // ✅ Safe
   
   // Never return encrypted card in API response
   // response.setCardNumber(encryptedCardNumber); // ❌ Wrong
   ```

4. **Use environment variables for encryption key in production**
   ```properties
   card.encryption.key=${CARD_ENCRYPTION_KEY}
   ```

5. **Rotate encryption keys periodically** (update key in config and re-encrypt database)

## Testing

Run the test suite to verify functionality:

```bash
mvn test -Dtest=CardEncryptionUtilTest
```

Test cases cover:
- PAN masking (full, partial, short, empty, null)
- Encryption/decryption round trips
- Card number validation
- Last 4 digits extraction
- Error handling

## Error Handling

```java
try {
    String encrypted = encryptionUtil.encryptCardNumber(cardNumber);
} catch (IllegalArgumentException e) {
    // Card number is null or empty
    throw new BusinessException("Invalid card number", "INVALID_CARD", 400);
} catch (Exception e) {
    // Encryption failed
    throw new BusinessException("Failed to process card", "ENCRYPTION_ERROR", 500, e);
}
```

## Migration Guide

To integrate this into existing code:

1. Add `CardEncryptionUtil` to services that handle cards
2. Encrypt existing card numbers in database
3. Update entity to store encrypted values
4. Update API responses to use masked PANs
5. Update tests to mock `CardEncryptionUtil`

## Files

- `util/CardEncryptionUtil.java` - Main encryption utility
- `config/EncryptionConfig.java` - Spring configuration
- `util/CardEncryptionUtilTest.java` - Unit tests
- `application.properties` - Configuration properties

