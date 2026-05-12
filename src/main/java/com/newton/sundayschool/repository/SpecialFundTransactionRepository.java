package com.newton.sundayschool.repository;

import com.newton.sundayschool.model.SpecialFundTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SpecialFundTransactionRepository extends JpaRepository<SpecialFundTransaction, UUID> {
    List<SpecialFundTransaction> findByFundIdOrderByTransactedAtDesc(UUID fundId);
    List<SpecialFundTransaction> findTop10ByFundIdOrderByTransactedAtDesc(UUID fundId);
}
