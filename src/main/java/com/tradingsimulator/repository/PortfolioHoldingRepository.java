package com.tradingsimulator.repository;

import com.tradingsimulator.entity.PortfolioHolding;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PortfolioHoldingRepository extends JpaRepository<PortfolioHolding, Long> {
    List<PortfolioHolding> findByPortfolioIdOrderByStockSymbolAsc(Long portfolioId);
    Optional<PortfolioHolding> findByPortfolioIdAndStockId(Long portfolioId, Long stockId);
    List<PortfolioHolding> findByStockId(Long stockId);

    @Modifying
    @Query("DELETE FROM PortfolioHolding h WHERE h.portfolio.id = :portfolioId")
    void deleteByPortfolioId(@Param("portfolioId") Long portfolioId);

    @Modifying
    @Query("DELETE FROM PortfolioHolding h WHERE h.stock.id = :stockId")
    void deleteByStockId(@Param("stockId") Long stockId);
}
