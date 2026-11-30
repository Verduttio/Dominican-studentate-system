package org.verduttio.dominicanappbackend.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.verduttio.dominicanappbackend.dto.salka.SalkaSemesterDatesDTO;
import org.verduttio.dominicanappbackend.dto.salka.SalkaSemesterPageDTO;
import org.verduttio.dominicanappbackend.service.SalkaService;
import org.verduttio.dominicanappbackend.dto.salka.SalkaWeeklyDutyAssignmentDTO;
import org.verduttio.dominicanappbackend.dto.salka.SalkaWeeklyPageDTO;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/salka")
public class SalkaController {

    private final SalkaService salkaService;

    public SalkaController(SalkaService salkaService) {
        this.salkaService = salkaService;
    }

    @GetMapping("/semester")
    public ResponseEntity<SalkaSemesterPageDTO> getSemesterPage() {
        return ResponseEntity.ok(salkaService.getSemesterPage());
    }

    @PutMapping("/semester/dates")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_DZIEKAN', 'Dziekan')")
    public ResponseEntity<Void> updateSemesterDates(
            @RequestBody SalkaSemesterDatesDTO request
    ) {
        salkaService.updateSemesterDates(request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/semester/{weekStart}/signup")
    public ResponseEntity<Void> signUpForWeek(
            @PathVariable LocalDate weekStart
    ) {
        salkaService.signUpForWeek(weekStart);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/semester/{weekStart}/signup")
    public ResponseEntity<Void> cancelSignupForWeek(
            @PathVariable LocalDate weekStart
    ) {
        salkaService.cancelSignupForWeek(weekStart);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/semester/{weekStart}/brothers/{userId}")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_DZIEKAN', 'Dziekan')")
    public ResponseEntity<Void> assignBrotherToWeek(
            @PathVariable LocalDate weekStart,
            @PathVariable Long userId
    ) {
        salkaService.assignBrotherToWeek(weekStart, userId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/semester/{weekStart}/brothers/{userId}")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_DZIEKAN', 'Dziekan')")
    public ResponseEntity<Void> removeBrotherFromWeek(
            @PathVariable LocalDate weekStart,
            @PathVariable Long userId
    ) {
        salkaService.removeBrotherFromWeek(weekStart, userId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/weekly")
    public ResponseEntity<SalkaWeeklyPageDTO> getWeeklyPage(
            @RequestParam(required = false) LocalDate weekStart
    ) {
        return ResponseEntity.ok(
                salkaService.getWeeklyPage(weekStart)
        );
    }

    @PutMapping("/weekly/{date}/{pora}")
    public ResponseEntity<Void> assignWeeklyDuty(
            @PathVariable LocalDate date,
            @PathVariable Integer pora,
            @RequestBody(required = false) SalkaWeeklyDutyAssignmentDTO request
    ) {
        salkaService.assignWeeklyDuty(date, pora, request);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/weekly/{date}/{pora}")
    public ResponseEntity<Void> removeWeeklyDuty(
            @PathVariable LocalDate date,
            @PathVariable Integer pora
    ) {
        salkaService.removeWeeklyDuty(date, pora);
        return ResponseEntity.noContent().build();
    }
}