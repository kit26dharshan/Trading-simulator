package com.tradingsimulator.repository;

import com.tradingsimulator.entity.SimulationRun;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SimulationRunRepository extends JpaRepository<SimulationRun, Long> {
    List<SimulationRun> findAllByOrderByCreatedAtDescIdDesc();
    List<SimulationRun> findByStockIdOrderByCreatedAtDescIdDesc(Long stockId);

    @Modifying
    @Query("DELETE FROM SimulationRun r WHERE r.stock.id = :stockId")
    void deleteByStockId(@Param("stockId") Long stockId);
}
