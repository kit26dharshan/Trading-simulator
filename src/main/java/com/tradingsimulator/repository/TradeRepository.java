package com.tradingsimulator.repository;

import com.tradingsimulator.entity.Trade;
import com.tradingsimulator.entity.TradeSide;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface TradeRepository extends JpaRepository<Trade, Long> {

    List<Trade> findBySimulationRunIdOrderByTradeDateAscIdAsc(Long simulationRunId);

    List<Trade> findByPortfolioIdAndSimulationRunIsNullOrderByTradeDateDescIdDesc(Long portfolioId);

    boolean existsByPortfolioIdAndStockIdAndSideAndSignalDateAndSimulationRunIsNull(
            Long portfolioId, Long stockId, TradeSide side, LocalDate signalDate);

    @Query("""
            SELECT t FROM Trade t JOIN t.stock s
            WHERE t.portfolio.id = :portfolioId
              AND t.simulationRun IS NULL
              AND (:stockId IS NULL OR s.id = :stockId)
              AND (:side IS NULL OR t.side = :side)
              AND (:startDate IS NULL OR t.tradeDate >= :startDate)
              AND (:endDate IS NULL OR t.tradeDate <= :endDate)
              AND (:search IS NULL OR LOWER(s.symbol) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(COALESCE(t.notes, '')) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<Trade> searchPortfolioTrades(
            @Param("portfolioId") Long portfolioId,
            @Param("stockId") Long stockId,
            @Param("side") TradeSide side,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("search") String search,
            Pageable pageable);

    @Query("""
            SELECT t FROM Trade t JOIN t.stock s
            WHERE t.portfolio.id = :portfolioId
              AND t.simulationRun IS NULL
              AND (:stockId IS NULL OR s.id = :stockId)
              AND (:side IS NULL OR t.side = :side)
              AND (:startDate IS NULL OR t.tradeDate >= :startDate)
              AND (:endDate IS NULL OR t.tradeDate <= :endDate)
            ORDER BY t.tradeDate DESC, t.id DESC
            """)
    List<Trade> findAllPortfolioTradesFiltered(
            @Param("portfolioId") Long portfolioId,
            @Param("stockId") Long stockId,
            @Param("side") TradeSide side,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    @Modifying
    @Query("DELETE FROM Trade t WHERE t.portfolio.id = :portfolioId AND t.simulationRun IS NULL")
    void deletePortfolioManualTrades(@Param("portfolioId") Long portfolioId);

    @Modifying
    @Query("DELETE FROM Trade t WHERE t.stock.id = :stockId")
    void deleteByStockId(@Param("stockId") Long stockId);

    @Modifying
    @Query("DELETE FROM Trade t WHERE t.simulationRun.id = :simId")
    void deleteBySimulationRunId(@Param("simId") Long simId);
}
