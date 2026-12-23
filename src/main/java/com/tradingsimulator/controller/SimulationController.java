package com.tradingsimulator.controller;

import com.tradingsimulator.dto.TradingDtos.SimulationRequest;
import com.tradingsimulator.dto.TradingDtos.SimulationRunDto;
import com.tradingsimulator.simulator.BacktestService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/simulations")
public class SimulationController {

    private final BacktestService backtestService;

    public SimulationController(BacktestService backtestService) {
        this.backtestService = backtestService;
    }

    @PostMapping
    public ResponseEntity<SimulationRunDto> runSimulation(@Valid @RequestBody SimulationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(backtestService.runBacktest(request));
    }

    @GetMapping
    public List<SimulationRunDto> listSimulations(@RequestParam(required = false) Long stockId) {
        return backtestService.listSimulations(stockId);
    }

    @GetMapping("/{id}")
    public SimulationRunDto getSimulation(@PathVariable Long id) {
        return backtestService.getSimulation(id);
    }
}
