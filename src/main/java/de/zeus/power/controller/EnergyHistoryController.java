package de.zeus.power.controller;

import de.zeus.power.entity.EnergyHistorySample;
import de.zeus.power.service.EnergyHistoryService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class EnergyHistoryController {
    private final EnergyHistoryService history;

    public EnergyHistoryController(EnergyHistoryService history) {
        this.history = history;
    }

    @GetMapping("/api/energy-history")
    public List<EnergyHistorySample> getHistory(@RequestParam long from, @RequestParam long to) {
        return history.between(from, to);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @org.springframework.web.bind.annotation.ExceptionHandler(IllegalArgumentException.class)
    void invalidRange() {}
}