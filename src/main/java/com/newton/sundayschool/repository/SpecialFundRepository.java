package com.newton.sundayschool.repository;

import com.newton.sundayschool.model.SpecialFund;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface SpecialFundRepository extends JpaRepository<SpecialFund, UUID> {
    Optional<SpecialFund> findByName(String name);
}
