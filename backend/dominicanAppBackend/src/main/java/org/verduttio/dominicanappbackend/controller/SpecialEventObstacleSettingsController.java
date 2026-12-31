
package org.verduttio.dominicanappbackend.controller;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.verduttio.dominicanappbackend.dto.specialevent.SpecialEventObstacleLegendUpdateDTO;
import org.verduttio.dominicanappbackend.dto.specialevent.SpecialEventObstacleSettingsDTO;
import org.verduttio.dominicanappbackend.dto.specialevent.SpecialEventObstacleVisibilityUpdateDTO;
import org.verduttio.dominicanappbackend.service.SpecialEventObstacleSettingsService;

@RestController
@RequestMapping("/api/special-event-obstacle-settings")
public class SpecialEventObstacleSettingsController {

    private final SpecialEventObstacleSettingsService settingsService;

    public SpecialEventObstacleSettingsController(
            SpecialEventObstacleSettingsService settingsService
    ) {
        this.settingsService = settingsService;
    }

    @GetMapping
    public SpecialEventObstacleSettingsDTO getSettings() {
        return settingsService.getSettings();
    }

    @PutMapping("/visibility")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> updateVisibility(
            @Valid @RequestBody SpecialEventObstacleVisibilityUpdateDTO request
    ) {
        settingsService.updateVisibility(request.specialEventId());
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/legend")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> updateLegend(
            @Valid @RequestBody SpecialEventObstacleLegendUpdateDTO request
    ) {
        settingsService.updateLegend(request.legend());
        return ResponseEntity.noContent().build();
    }
}
