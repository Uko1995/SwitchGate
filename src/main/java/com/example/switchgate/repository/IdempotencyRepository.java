package com.example.switchgate.repository;

import com.example.switchgate.entity.IdempotencyRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface IdempotencyRepository extends JpaRepository<IdempotencyRecord, String> {
}
