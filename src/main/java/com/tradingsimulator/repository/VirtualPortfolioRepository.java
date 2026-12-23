package com.tradingsimulator.repository;

import com.tradingsimulator.entity.VirtualPortfolio;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface VirtualPortfolioRepository extends JpaRepository<VirtualPortfolio, Long> {
    Optional<VirtualPortfolio> findByName(String name);
}
