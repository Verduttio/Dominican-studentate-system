package org.verduttio.dominicanappbackend.service;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.verduttio.dominicanappbackend.domain.GlobalSettings;
import org.verduttio.dominicanappbackend.domain.Schedule;
import org.verduttio.dominicanappbackend.domain.Task;
import org.verduttio.dominicanappbackend.domain.User;
import org.verduttio.dominicanappbackend.dto.salka.SalkaSemesterDatesDTO;
import org.verduttio.dominicanappbackend.dto.salka.SalkaSemesterPageDTO;
import org.verduttio.dominicanappbackend.repository.GlobalSettingsRepository;
import org.verduttio.dominicanappbackend.repository.ScheduleRepository;
import org.verduttio.dominicanappbackend.repository.TaskRepository;
import org.verduttio.dominicanappbackend.security.SecurityUtils;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class SalkaService {

    private static final String SEMESTER_START_KEY = "salka_semester_start";
    private static final String SEMESTER_END_KEY = "salka_semester_end";

    private static final String SR_ABBREV = "SR";
    private static final String PR_ABBREV = "PR";

    private static final Set<String> MANAGER_AUTHORITIES = Set.of(
            "ROLE_ADMIN",
            "ROLE_DZIEKAN",
            "Dziekan"
    );

    private final ScheduleRepository scheduleRepository;
    private final TaskRepository taskRepository;
    private final GlobalSettingsRepository globalSettingsRepository;
    private final UserService userService;

    public SalkaService(
            ScheduleRepository scheduleRepository,
            TaskRepository taskRepository,
            GlobalSettingsRepository globalSettingsRepository,
            UserService userService
    ) {
        this.scheduleRepository = scheduleRepository;
        this.taskRepository = taskRepository;
        this.globalSettingsRepository = globalSettingsRepository;
        this.userService = userService;
    }

    @Transactional(readOnly = true)
    public SalkaSemesterPageDTO getSemesterPage() {
        LocalDate semesterStart = getSettingDate(SEMESTER_START_KEY);
        LocalDate semesterEnd = getSettingDate(SEMESTER_END_KEY);

        List<User> eligibleBrothers = getEligibleBrothers();

        Map<LocalDate, Map<Long, SalkaSemesterPageDTO.Brother>> brothersByWeek =
                new HashMap<>();

        Map<Long, Long> countByUser = new HashMap<>();

        List<SalkaSemesterPageDTO.Week> weeks = new ArrayList<>();

        boolean semesterConfigured =
                semesterStart != null
                        && semesterEnd != null
                        && !semesterStart.isAfter(semesterEnd);

        if (semesterConfigured) {
            Task srTask = getRegularTaskByAbbrev(SR_ABBREV);
            Task prTask = getRegularTaskByAbbrev(PR_ABBREV);

            List<Schedule> scheduleEntries =
                    scheduleRepository.findAllByTaskIdsAndDateRange(
                            List.of(srTask.getId(), prTask.getId()),
                            semesterStart,
                            semesterEnd.plusWeeks(1)
                    );

            for (Schedule entry : scheduleEntries) {
                Long taskId = entry.getTask().getId();
                LocalDate scheduleDate = entry.getDate();

                LocalDate weekStart = null;

                if (taskId.equals(srTask.getId())) {
                    // SR przypisuje brata do tygodnia zaczynającego się tego dnia.
                    weekStart = scheduleDate;
                } else if (taskId.equals(prTask.getId())) {
                    // PR przypisuje brata do tygodnia rozpoczętego tydzień wcześniej.
                    weekStart = scheduleDate.minusWeeks(1);
                }

                if (weekStart == null
                        || scheduleDate.getDayOfWeek() != DayOfWeek.SUNDAY
                        || weekStart.isBefore(semesterStart)
                        || weekStart.isAfter(semesterEnd)) {
                    continue;
                }

                User user = entry.getUser();

                SalkaSemesterPageDTO.Brother brother =
                        new SalkaSemesterPageDTO.Brother(
                                user.getId(),
                                user.getName(),
                                user.getSurname()
                        );

                brothersByWeek
                        .computeIfAbsent(weekStart, ignored -> new LinkedHashMap<>())
                        .putIfAbsent(user.getId(), brother);
            }

            // Każdy brat jest liczony najwyżej raz w danym tygodniu,
            // nawet jeśli ma zarówno SR, jak i PR.
            for (Map<Long, SalkaSemesterPageDTO.Brother> weekBrothers
                    : brothersByWeek.values()) {

                for (Long userId : weekBrothers.keySet()) {
                    countByUser.merge(userId, 1L, Long::sum);
                }
            }

            for (LocalDate weekStart = semesterStart;
                 !weekStart.isAfter(semesterEnd);
                 weekStart = weekStart.plusWeeks(1)) {

                List<SalkaSemesterPageDTO.Brother> assignedBrothers =
                        brothersByWeek
                                .getOrDefault(weekStart, Map.of())
                                .values()
                                .stream()
                                .sorted(
                                        Comparator
                                                .comparing(
                                                        (SalkaSemesterPageDTO.Brother b)
                                                                -> sortable(b.surname())
                                                )
                                                .thenComparing(
                                                        b -> sortable(b.name())
                                                )
                                )
                                .toList();

                weeks.add(new SalkaSemesterPageDTO.Week(
                        weekStart,
                        weekStart.plusDays(6),
                        assignedBrothers
                ));
            }
        }

        List<SalkaSemesterPageDTO.UserStats> statistics =
                eligibleBrothers.stream()
                        .map(user -> new SalkaSemesterPageDTO.UserStats(
                                user.getId(),
                                user.getName(),
                                user.getSurname(),
                                countByUser.getOrDefault(user.getId(), 0L)
                        ))
                        .toList();

        return new SalkaSemesterPageDTO(
                semesterStart,
                semesterEnd,
                canManageSalka(),
                weeks,
                statistics
        );
    }

    @Transactional
    public void updateSemesterDates(SalkaSemesterDatesDTO request) {
        if (request.startDate() == null || request.endDate() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Należy podać obie daty semestru"
            );
        }

        if (request.startDate().getDayOfWeek() != DayOfWeek.SUNDAY
                || request.endDate().getDayOfWeek() != DayOfWeek.SUNDAY) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Początek i koniec semestru muszą przypadać w niedzielę"
            );
        }

        if (request.startDate().isAfter(request.endDate())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Data początku semestru nie może być późniejsza niż data końca"
            );
        }

        saveSetting(SEMESTER_START_KEY, request.startDate().toString());
        saveSetting(SEMESTER_END_KEY, request.endDate().toString());
    }

    @Transactional
    public void signUpForWeek(LocalDate weekStart) {
        validateWeekStart(weekStart);

        User currentUser = SecurityUtils.getCurrentUser();

        if (!isEligibleBrother(currentUser)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Tylko brat może zapisać się na dyżur w Salce"
            );
        }

        Task srTask = getRegularTaskByAbbrev(SR_ABBREV);
        Task prTask = getRegularTaskByAbbrev(PR_ABBREV);

        LocalDate prDate = weekStart.plusWeeks(1);

        List<Schedule> existingEntries =
                scheduleRepository.findAllByTaskIdsAndDateRange(
                        List.of(srTask.getId(), prTask.getId()),
                        weekStart,
                        prDate
                );

        boolean alreadyAssigned = existingEntries.stream()
                .anyMatch(entry ->
                        entry.getUser().getId().equals(currentUser.getId())
                                && (
                                (entry.getTask().getId().equals(srTask.getId())
                                        && entry.getDate().equals(weekStart))
                                        ||
                                        (entry.getTask().getId().equals(prTask.getId())
                                                && entry.getDate().equals(prDate))
                        )
                );

        if (alreadyAssigned) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Jesteś już przypisany do tego tygodnia"
            );
        }

        // Celowo nie ma limitu trzech osób po stronie backendu.
        // Limit standardowych zapisów będzie egzekwowany przez frontend.
        scheduleRepository.saveAll(List.of(
                new Schedule(srTask, currentUser, weekStart),
                new Schedule(prTask, currentUser, prDate)
        ));
    }

    @Transactional
    public void cancelSignupForWeek(LocalDate weekStart) {
        validateWeekStart(weekStart);

        User currentUser = SecurityUtils.getCurrentUser();

        Task srTask = getRegularTaskByAbbrev(SR_ABBREV);
        Task prTask = getRegularTaskByAbbrev(PR_ABBREV);

        LocalDate prDate = weekStart.plusWeeks(1);

        List<Schedule> existingEntries =
                scheduleRepository.findAllByTaskIdsAndDateRange(
                        List.of(srTask.getId(), prTask.getId()),
                        weekStart,
                        prDate
                );

        boolean hasAssignment = existingEntries.stream()
                .anyMatch(entry ->
                        entry.getUser().getId().equals(currentUser.getId())
                                && (
                                (entry.getTask().getId().equals(srTask.getId())
                                        && entry.getDate().equals(weekStart))
                                        ||
                                        (entry.getTask().getId().equals(prTask.getId())
                                                && entry.getDate().equals(prDate))
                        )
                );

        if (!hasAssignment) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Nie jesteś zapisany na ten tydzień"
            );
        }

        // Usuwamy oba możliwe wpisy. Jeśli po zamianie pozostał
        // tylko jeden, usunięty zostanie właśnie ten jeden.
        scheduleRepository.deleteAllByUserIdAndTaskIdAndDateBetween(
                currentUser.getId(),
                srTask.getId(),
                weekStart,
                weekStart
        );

        scheduleRepository.deleteAllByUserIdAndTaskIdAndDateBetween(
                currentUser.getId(),
                prTask.getId(),
                prDate,
                prDate
        );
    }

    private void validateWeekStart(LocalDate weekStart) {
        if (weekStart == null || weekStart.getDayOfWeek() != DayOfWeek.SUNDAY) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Dyżur musi rozpoczynać się w niedzielę"
            );
        }

        LocalDate semesterStart = getSettingDate(SEMESTER_START_KEY);
        LocalDate semesterEnd = getSettingDate(SEMESTER_END_KEY);

        if (semesterStart == null || semesterEnd == null) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Semestr Salek nie został jeszcze skonfigurowany"
            );
        }

        if (weekStart.isBefore(semesterStart) || weekStart.isAfter(semesterEnd)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Tydzień znajduje się poza skonfigurowanym semestrem"
            );
        }
    }

    private Task getRegularTaskByAbbrev(String abbreviation) {
        List<Task> tasks =
                taskRepository.findAllRegularTasksByNameAbbrev(abbreviation);

        if (tasks.size() != 1) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Oczekiwano dokładnie jednego zwykłego taska "
                            + abbreviation
                            + ", znaleziono: "
                            + tasks.size()
            );
        }

        return tasks.get(0);
    }

    private List<User> getEligibleBrothers() {
        return userService.getUsersWhichHaveAnyOfRoles(List.of("Brat"))
                .stream()
                .filter(User::isEnabled)
                .filter(user -> user.getRoles().stream()
                        .noneMatch(role -> role.getName().equals("ROLE_GUEST")))
                .toList();
    }

    private boolean isEligibleBrother(User user) {
        return user.isEnabled()
                && user.getRoles().stream()
                .anyMatch(role -> role.getName().equals("Brat"))
                && user.getRoles().stream()
                .noneMatch(role -> role.getName().equals("ROLE_GUEST"));
    }

    private LocalDate getSettingDate(String key) {
        return globalSettingsRepository.findByKey(key)
                .map(GlobalSettings::getValue)
                .filter(value -> value != null && !value.isBlank())
                .map(LocalDate::parse)
                .orElse(null);
    }

    private void saveSetting(String key, String value) {
        GlobalSettings setting = globalSettingsRepository.findByKey(key)
                .orElseGet(() -> new GlobalSettings(key, value));

        setting.setValue(value);
        globalSettingsRepository.save(setting);
    }

    private boolean canManageSalka() {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null) {
            return false;
        }

        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(MANAGER_AUTHORITIES::contains);
    }

    private String sortable(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}