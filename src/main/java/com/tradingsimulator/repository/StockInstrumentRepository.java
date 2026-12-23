package com.tradingsimulator.repository;

import com.tradingsimulator.entity.StockInstrument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface StockInstrumentRepository extends JpaRepository<StockInstrument, Long> {
    Optional<StockInstrument> findBySymbolIgnoreCase(String symbol);
    boolean existsBySymbolIgnoreCase(String symbol);
    List<StockInstrument> findAllByOrderBySymbolAsc();
}
