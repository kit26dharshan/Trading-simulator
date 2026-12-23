package com.tradingsimulator.repository;

import com.tradingsimulator.entity.StockPrice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface StockPriceRepository extends JpaRepository<StockPrice, Long> {
    List<StockPrice> findByStockIdOrderByPriceDateAsc(Long stockId);

    List<StockPrice> findByStockIdAndPriceDateBetweenOrderByPriceDateAsc(
            Long stockId, LocalDate startDate, LocalDate endDate);

    Optional<StockPrice> findByStockIdAndPriceDate(Long stockId, LocalDate priceDate);

    Optional<StockPrice> findTopByStockIdOrderByPriceDateDesc(Long stockId);

    Optional<StockPrice> findTopByStockIdAndPriceDateLessThanEqualOrderByPriceDateDesc(Long stockId, LocalDate date);

    long countByStockId(Long stockId);

    @Modifying
    @Query("DELETE FROM StockPrice p WHERE p.stock.id = :stockId")
    void deleteByStockId(@Param("stockId") Long stockId);
}
