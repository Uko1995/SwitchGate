# ApiResponse Implementation Guide

## Overview
This project implements a standardized `ApiResponse` wrapper for all REST API responses. This ensures consistency across all endpoints and provides a structured format for success, error, and paginated responses.

## Components

### 1. ApiResponse (dto/ApiResponse.java)
Generic response wrapper with the following structure:
```java
{
  "success": boolean,
  "statusCode": int,
  "message": string,
  "data": T,
  "error": {
    "errorCode": string,
    "message": string,
    "details": string
  },
  "pagination": {
    "page": int,
    "size": int,
    "totalElements": long,
    "totalPages": int,
    "hasNext": boolean,
    "hasPrevious": boolean
  },
  "timestamp": LocalDateTime
}
```

### 2. GlobalExceptionHandler (exception/GlobalExceptionHandler.java)
Centralized exception handling that automatically:
- Catches validation errors and returns 400 responses
- Catches BusinessExceptions with proper status codes
- Catches ResourceNotFoundExceptions with 404 responses
- Catches all other exceptions with 500 responses

All exceptions are automatically converted to ApiResponse format.

### 3. Custom Exceptions

#### BusinessException (exception/BusinessException.java)
Use for business logic errors:
```java
throw new BusinessException("Error message", "ERROR_CODE", HttpStatus.BAD_REQUEST.value());
throw new BusinessException("Error message", "ERROR_CODE", statusCode, "Details");
```

#### ResourceNotFoundException (exception/ResourceNotFoundException.java)
Use when resources are not found:
```java
throw new ResourceNotFoundException("Transaction not found");
throw new ResourceNotFoundException("Transaction", "id", "12345");
```

## Usage Examples

### Success Response
```java
@GetMapping("/api/users/{id}")
public ResponseEntity<ApiResponse<UserDTO>> getUser(@PathVariable Long id) {
    UserDTO user = userService.getUser(id);
    return ResponseEntity.ok(
        ApiResponse.success(user, "User retrieved successfully")
    );
}

// Response:
{
  "success": true,
  "statusCode": 200,
  "message": "User retrieved successfully",
  "data": { "id": 1, "name": "John" },
  "timestamp": "2026-05-20T10:30:00"
}
```

### Success with Custom Status Code
```java
@PostMapping("/api/users")
public ResponseEntity<ApiResponse<UserDTO>> createUser(@Valid @RequestBody UserRequest request) {
    UserDTO user = userService.createUser(request);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(user, "User created successfully", 201));
}

// Response: 201
{
  "success": true,
  "statusCode": 201,
  "message": "User created successfully",
  "data": { "id": 1, "name": "John" },
  "timestamp": "2026-05-20T10:30:00"
}
```

### Success with Pagination
```java
@GetMapping("/api/users")
public ResponseEntity<ApiResponse<List<UserDTO>>> getUsers(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "10") int size) {
    Page<User> userPage = userService.getUsers(page, size);
    List<UserDTO> users = userPage.getContent().stream()
        .map(UserMapper::toDTO)
        .toList();
    
    ApiResponse.PaginationDetails pagination = ApiResponse.PaginationDetails.of(
        page, size, userPage.getTotalElements());
    
    return ResponseEntity.ok(
        ApiResponse.success(users, "Users retrieved successfully", pagination)
    );
}

// Response:
{
  "success": true,
  "statusCode": 200,
  "message": "Users retrieved successfully",
  "data": [ ... ],
  "pagination": {
    "page": 0,
    "size": 10,
    "totalElements": 50,
    "totalPages": 5,
    "hasNext": true,
    "hasPrevious": false
  },
  "timestamp": "2026-05-20T10:30:00"
}
```

### Validation Error (Automatic - Global Exception Handler)
```java
@PostMapping("/api/users")
public ResponseEntity<ApiResponse<Object>> createUser(@Valid @RequestBody UserRequest request) {
    // If validation fails (e.g., email is invalid)...
}

// Response: 400
{
  "success": false,
  "statusCode": 400,
  "message": "Validation failed",
  "error": {
    "errorCode": "VALIDATION_ERROR",
    "message": "Validation failed",
    "details": "Email must be a valid email address"
  },
  "timestamp": "2026-05-20T10:30:00"
}
```

### Business Exception (Manual Throw)
```java
@PostMapping("/api/transactions")
public ResponseEntity<ApiResponse<Object>> processTransaction(@RequestBody TransactionRequest request) {
    if (request.getAmount() <= 0) {
        throw new BusinessException(
            "Invalid transaction amount",
            "INVALID_AMOUNT",
            HttpStatus.BAD_REQUEST.value()
        );
    }
    // Process transaction...
}

// Response: 400
{
  "success": false,
  "statusCode": 400,
  "message": "Invalid transaction amount",
  "error": {
    "errorCode": "INVALID_AMOUNT",
    "message": "Invalid transaction amount",
    "details": null
  },
  "timestamp": "2026-05-20T10:30:00"
}
```

### Resource Not Found Exception
```java
@GetMapping("/api/transactions/{id}")
public ResponseEntity<ApiResponse<TransactionDTO>> getTransaction(@PathVariable String id) {
    Transaction transaction = transactionService.getTransaction(id)
        .orElseThrow(() -> new ResourceNotFoundException("Transaction", "id", id));
    return ResponseEntity.ok(
        ApiResponse.success(TransactionMapper.toDTO(transaction), "Transaction retrieved")
    );
}

// Response: 404
{
  "success": false,
  "statusCode": 404,
  "message": "Transaction not found with id: 'tx123'",
  "error": {
    "errorCode": "RESOURCE_NOT_FOUND",
    "message": "Transaction not found with id: 'tx123'",
    "details": "Transaction not found with id: 'tx123'"
  },
  "timestamp": "2026-05-20T10:30:00"
}
```

### Unhandled Exception (Automatic - Global Exception Handler)
```java
// Any unhandled exception in a @RestController

// Response: 500
{
  "success": false,
  "statusCode": 500,
  "message": "An unexpected error occurred",
  "error": {
    "errorCode": "INTERNAL_SERVER_ERROR",
    "message": "An unexpected error occurred",
    "details": "Null pointer exception occurred"
  },
  "timestamp": "2026-05-20T10:30:00"
}
```

## Error Code Conventions

Common error codes used in the application:
- `VALIDATION_ERROR` - Request validation failed (400)
- `RESOURCE_NOT_FOUND` - Resource not found (404)
- `INVALID_AMOUNT` - Invalid transaction amount (400)
- `INSUFFICIENT_BALANCE` - Insufficient balance (400)
- `DUPLICATE_IDEMPOTENCY_KEY` - Duplicate idempotency key (409)
- `INTERNAL_SERVER_ERROR` - Unexpected server error (500)

## Best Practices

1. **Always use ApiResponse** for REST endpoints
2. **Throw appropriate exceptions** instead of returning error responses manually
3. **Use meaningful error codes** for client handling
4. **Include details** for debugging purposes (won't expose to clients)
5. **Use pagination** for list endpoints
6. **Validate input** with @Valid annotations

## Files

- `dto/ApiResponse.java` - Main response wrapper class
- `exception/GlobalExceptionHandler.java` - Centralized exception handling
- `exception/BusinessException.java` - Custom business exception
- `exception/ResourceNotFoundException.java` - Custom resource not found exception
- `controller/HealthController.java` - Example controller implementation

