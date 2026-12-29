package com.queueless.repository;

import com.queueless.entity.TokenCounter;
import com.queueless.entity.TokenCounterId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TokenCounterRepository extends JpaRepository<TokenCounter, TokenCounterId> {
}
