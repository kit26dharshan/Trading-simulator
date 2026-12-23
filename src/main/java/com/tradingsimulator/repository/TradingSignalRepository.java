package com.tradingsimulator.repository;

import com.tradingsimulator.entity.TradingSignal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TradingSignalRepository extends JpaRepository<TradingSignal, Long> {
    List<TradingSignal> findByStockIdOrderBySignalDateAsc(Long stockId);

    List<TradingSignal> findByStockIdAndShortSmaPeriodAndLongSmaPeriodOrderBySignalDateAsc(
            Long stockId, int shortSmaPeriod, int longSmaPeriod);

    List<TradingSignal> findByStockIdAndShortSmaPeriodAndLongSmaPeriodAndSignalDateBetweenOrderBySignalDateAsc(
            Long stockId, int shortSmaPeriod, int longSmaPeriod, LocalDate startDate, LocalDate endDate);

    Optional<TradingSignal> findTopByStockIdAndShortSmaPeriodAndLongSmaPeriodOrderBySignalDateDesc(
            Long stockId, int shortSmaPeriod, int longSmaPeriod);

    Optional<TradingSignal> findTopByStockIdOrderBySignalDateDescIdDesc(Long stockId);

    @Modifying
    @Query("DELETE FROM TradingSignal s WHERE s.stock.id = :stockId")
    void deleteByStockId(@Param("stockId") Long stockId);

    @Modifying
    @Query("DELETE FROM TradingSignal s WHERE s.stock.id = :stockId AND s.shortSmaPeriod = :shortP AND s.longSmaPeriod = :longP")
    void deleteByStockIdAndPeriods(@Param("stockId") Long stockId, @Param("shortP") int shortP, @Param("longP") int longP);
}
