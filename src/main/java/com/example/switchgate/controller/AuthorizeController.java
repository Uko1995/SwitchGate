package com.example.switchgate.controller;

import com.example.switchgate.dto.ApiResponse;
import com.example.switchgate.dto.AuthorizeRequest;
import com.example.switchgate.dto.AuthorizeResponse;
import com.example.switchgate.service.IdempotencyService;
import com.example.switchgate.service.TransactionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;

@RestController
@RequestMapping("/api/v1/")
@Slf4j
@RequiredArgsConstructor
public class AuthorizeController {

    private final TransactionService transactionService;
    private final IdempotencyService idempotencyService;

    @GetMapping
    public ResponseEntity<ApiResponse<String>> home() {return ResponseEntity.ok(ApiResponse.success("SwitchGate API is running."));}

    @PostMapping("/authorize")
    public ResponseEntity<ApiResponse<AuthorizeResponse>> authorize(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody AuthorizeRequest request) {

        log.info("Authorize request received for merchant: {}, amount: {} {}",
                request.getMerchantId(), request.getAmount(), request.getCurrency());

        Optional<AuthorizeResponse> cached = idempotencyService.getCachedResponse(idempotencyKey);
        if (cached.isPresent()) {
            log.info("Returning cached response for idempotency key: {}", idempotencyKey);
            return ResponseEntity.ok(ApiResponse.success(cached.get(), "Authorization successful (cached)"));
        }

        AuthorizeResponse response = transactionService.authorize(request, idempotencyKey);
        idempotencyService.cacheResponse(idempotencyKey, response);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "Authorization successful"));
    }
}
