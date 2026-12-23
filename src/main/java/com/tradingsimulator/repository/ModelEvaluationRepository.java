package com.tradingsimulator.repository;

import com.tradingsimulator.entity.ModelEvaluation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ModelEvaluationRepository extends JpaRepository<ModelEvaluation, Long> {
    Optional<ModelEvaluation> findByModelId(Long modelId);

    @Modifying
    @Query("DELETE FROM ModelEvaluation e WHERE e.model.stock.id = :stockId")
    void deleteByStockId(@Param("stockId") Long stockId);
}
