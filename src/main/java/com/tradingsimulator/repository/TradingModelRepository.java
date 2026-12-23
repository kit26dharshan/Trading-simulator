package com.tradingsimulator.repository;

import com.tradingsimulator.entity.TradingModel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TradingModelRepository extends JpaRepository<TradingModel, Long> {
    Optional<TradingModel> findTopByStockIdOrderByTrainedAtDescIdDesc(Long stockId);
    List<TradingModel> findByStockIdOrderByTrainedAtDescIdDesc(Long stockId);

    @Modifying
    @Query("DELETE FROM TradingModel m WHERE m.stock.id = :stockId")
    void deleteByStockId(@Param("stockId") Long stockId);
}
