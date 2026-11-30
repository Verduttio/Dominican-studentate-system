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
import org.verduttio.dominicanappbackend.domain.SalkaDuty;
import org.verduttio.dominicanappbackend.dto.salka.SalkaWeeklyDutyAssignmentDTO;
import org.verduttio.dominicanappbackend.dto.salka.SalkaWeeklyPageDTO;
import org.verduttio.dominicanappbackend.repository.SalkaDutyRepository;

import java.time.temporal.TemporalAdjusters;
import java.util.Objects;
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

    private final SalkaDutyRepository salkaDutyRepository;

    public SalkaService(
            ScheduleRepository scheduleRepository,
            TaskRepository taskRepository,
            GlobalSettingsRepository globalSettingsRepository,
            UserService userService, SalkaDutyRepository salkaDutyRepository
    ) {
        this.scheduleRepository = scheduleRepository;
        this.taskRepository = taskRepository;
        this.globalSettingsRepository = globalSettingsRepository;
        this.userService = userService;
        this.salkaDutyRepository = salkaDutyRepository;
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

    @Transactional
    public void assignBrotherToWeek(LocalDate weekStart, Long userId) {
        validateWeekStart(weekStart);

        User brother = userService.getUserById(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Nie znaleziono użytkownika"
                ));

        if (!isEligibleBrother(brother)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Wybrany użytkownik nie jest aktywnym bratem"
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
                        entry.getUser().getId().equals(brother.getId())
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
                    "Ten brat jest już przypisany do tego tygodnia"
            );
        }

        scheduleRepository.saveAll(List.of(
                new Schedule(srTask, brother, weekStart),
                new Schedule(prTask, brother, prDate)
        ));
    }

    @Transactional
    public void removeBrotherFromWeek(LocalDate weekStart, Long userId) {
        validateWeekStart(weekStart);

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
                        entry.getUser().getId().equals(userId)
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
                    "Ten brat nie jest przypisany do tego tygodnia"
            );
        }

        scheduleRepository.deleteAllByUserIdAndTaskIdAndDateBetween(
                userId,
                srTask.getId(),
                weekStart,
                weekStart
        );

        scheduleRepository.deleteAllByUserIdAndTaskIdAndDateBetween(
                userId,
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

    @Transactional(readOnly = true)
    public SalkaWeeklyPageDTO getWeeklyPage(LocalDate requestedWeekStart) {

        boolean canManage = canManageSalka();

        User currentUser = SecurityUtils.getCurrentUser();

        List<LocalDate> weekStarts;

        Map<LocalDate, Map<Long, SalkaWeeklyPageDTO.Brother>> brothersByWeek =
                new HashMap<>();

        if (canManage) {
            // Dziekan/admin widzi jeden tydzień — domyślnie aktualny.
            LocalDate weekStart = requestedWeekStart != null
                    ? requestedWeekStart
                    : LocalDate.now().with(
                    TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY)
            );

            if (weekStart.getDayOfWeek() != DayOfWeek.SUNDAY) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Tydzień musi rozpoczynać się w niedzielę"
                );
            }

            weekStarts = List.of(weekStart);

            brothersByWeek = getAssignedBrothersByWeek(
                    weekStart,
                    weekStart
            );

        } else {
            // Zwykły brat widzi wszystkie tygodnie, do których jest przypisany.
            LocalDate semesterStart = getSettingDate(SEMESTER_START_KEY);
            LocalDate semesterEnd = getSettingDate(SEMESTER_END_KEY);

            if (semesterStart == null
                    || semesterEnd == null
                    || semesterStart.isAfter(semesterEnd)) {

                return new SalkaWeeklyPageDTO(
                        false,
                        List.of()
                );
            }

            brothersByWeek = getAssignedBrothersByWeek(
                    semesterStart,
                    semesterEnd
            );

            weekStarts = brothersByWeek.entrySet().stream()
                    .filter(entry ->
                            entry.getValue().containsKey(currentUser.getId())
                    )
                    .map(Map.Entry::getKey)
                    .sorted()
                    .toList();
        }

        List<SalkaWeeklyPageDTO.Week> weeks = new ArrayList<>();

        for (LocalDate weekStart : weekStarts) {

            LocalDate weekEnd = weekStart.plusDays(6);

            Map<Long, SalkaWeeklyPageDTO.Brother> assignedMap =
                    brothersByWeek.getOrDefault(weekStart, Map.of());

            List<SalkaWeeklyPageDTO.Brother> assignedBrothers =
                    assignedMap.values().stream()
                            .sorted(
                                    Comparator
                                            .comparing(
                                                    (SalkaWeeklyPageDTO.Brother b)
                                                            -> sortable(b.surname())
                                            )
                                            .thenComparing(
                                                    b -> sortable(b.name())
                                            )
                            )
                            .toList();

            List<SalkaDuty> duties =
                    salkaDutyRepository.findAllByDateBetweenOrderByDateAscPoraAsc(
                            weekStart,
                            weekEnd
                    );

            List<SalkaWeeklyPageDTO.Duty> dutyDTOs = duties.stream()
                    .map(duty -> new SalkaWeeklyPageDTO.Duty(
                            duty.getId(),
                            duty.getDate(),
                            duty.getPora(),
                            duty.getUser().getId(),
                            duty.getUser().getName(),
                            duty.getUser().getSurname()
                    ))
                    .toList();

            // Statystyki obejmują wszystkich przypisanych braci,
            // niezależnie od tego, czy jest ich trzech, czterech, czy więcej.
            List<SalkaWeeklyPageDTO.UserStats> statistics =
                    assignedBrothers.stream()
                            .map(brother -> {
                                long count = duties.stream()
                                        .filter(duty ->
                                                duty.getUser().getId()
                                                        .equals(brother.userId())
                                        )
                                        .count();

                                return new SalkaWeeklyPageDTO.UserStats(
                                        brother.userId(),
                                        brother.name(),
                                        brother.surname(),
                                        count
                                );
                            })
                            .toList();

            weeks.add(new SalkaWeeklyPageDTO.Week(
                    weekStart,
                    weekEnd,
                    assignedBrothers,
                    dutyDTOs,
                    statistics
            ));
        }

        return new SalkaWeeklyPageDTO(
                canManage,
                weeks
        );
    }

    private Map<LocalDate, Map<Long, SalkaWeeklyPageDTO.Brother>>
    getAssignedBrothersByWeek(LocalDate startDate, LocalDate endDate) {

        Task srTask = getRegularTaskByAbbrev(SR_ABBREV);
        Task prTask = getRegularTaskByAbbrev(PR_ABBREV);

        List<Schedule> entries =
                scheduleRepository.findAllByTaskIdsAndDateRange(
                        List.of(srTask.getId(), prTask.getId()),
                        startDate,
                        endDate.plusWeeks(1)
                );

        Map<LocalDate, Map<Long, SalkaWeeklyPageDTO.Brother>> result =
                new HashMap<>();

        for (Schedule entry : entries) {

            LocalDate scheduleDate = entry.getDate();

            if (scheduleDate.getDayOfWeek() != DayOfWeek.SUNDAY) {
                continue;
            }

            LocalDate weekStart;

            if (entry.getTask().getId().equals(srTask.getId())) {
                weekStart = scheduleDate;

            } else if (entry.getTask().getId().equals(prTask.getId())) {
                weekStart = scheduleDate.minusWeeks(1);

            } else {
                continue;
            }

            if (weekStart.isBefore(startDate) || weekStart.isAfter(endDate)) {
                continue;
            }

            User user = entry.getUser();

            SalkaWeeklyPageDTO.Brother brother =
                    new SalkaWeeklyPageDTO.Brother(
                            user.getId(),
                            user.getName(),
                            user.getSurname()
                    );

            result.computeIfAbsent(
                    weekStart,
                    ignored -> new LinkedHashMap<>()
            ).putIfAbsent(user.getId(), brother);
        }

        return result;
    }

    @Transactional
    public void assignWeeklyDuty(
            LocalDate date,
            Integer pora,
            SalkaWeeklyDutyAssignmentDTO request
    ) {
        validateWeeklyDutyDateAndPora(date, pora);

        if (date.getDayOfWeek() == DayOfWeek.SATURDAY && pora == 3) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Sobota wieczorem jest zablokowana"
            );
        }

        User currentUser = SecurityUtils.getCurrentUser();
        boolean canManage = canManageSalka();

        Long requestedUserId = request == null ? null : request.userId();

        if (!canManage
                && requestedUserId != null
                && !Objects.equals(requestedUserId, currentUser.getId())) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Możesz przypisać do komórki wyłącznie siebie"
            );
        }

        User targetUser;

        if (canManage && requestedUserId != null) {
            targetUser = userService.getUserById(requestedUserId)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "Nie znaleziono użytkownika"
                    ));
        } else {
            targetUser = currentUser;
        }

        if (!isEligibleBrother(targetUser)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Do dyżuru można przypisać wyłącznie aktywnego Brata"
            );
        }

        LocalDate weekStart = date.with(
                TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY)
        );

        Map<Long, SalkaWeeklyPageDTO.Brother> assignedBrothers =
                getAssignedBrothersByWeek(weekStart, weekStart)
                        .getOrDefault(weekStart, Map.of());

        if (!assignedBrothers.containsKey(targetUser.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Brat nie jest przypisany do tego tygodnia"
            );
        }

        if (!canManage
                && !assignedBrothers.containsKey(currentUser.getId())) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Nie jesteś przypisany do tego tygodnia"
            );
        }

        if (salkaDutyRepository.existsByDateAndPora(date, pora)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ta komórka grafiku jest już zajęta"
            );
        }

        SalkaDuty duty = new SalkaDuty();
        duty.setDate(date);
        duty.setPora(pora);
        duty.setUser(targetUser);

        salkaDutyRepository.save(duty);
    }

    @Transactional
    public void removeWeeklyDuty(LocalDate date, Integer pora) {

        validateWeeklyDutyDateAndPora(date, pora);

        User currentUser = SecurityUtils.getCurrentUser();
        boolean canManage = canManageSalka();

        SalkaDuty duty = salkaDutyRepository.findByDateAndPora(date, pora)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Ta komórka jest już pusta"
                ));

        if (!canManage
                && !Objects.equals(
                duty.getUser().getId(),
                currentUser.getId()
        )) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Możesz usunąć tylko własny wpis"
            );
        }

        salkaDutyRepository.delete(duty);
    }

    private void validateWeeklyDutyDateAndPora(
            LocalDate date,
            Integer pora
    ) {
        if (date == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Nieprawidłowa data"
            );
        }

        if (pora == null || pora < 0 || pora > 3) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Nieprawidłowa pora dyżuru"
            );
        }
    }
}