import React, { useCallback, useEffect, useState } from "react";
import {
    SalkaWeeklyDuty,
    SalkaWeeklyDutyAssignmentDTO,
    SalkaWeeklyPageDTO,
    SalkaWeeklyWeek
} from "../../models/Interfaces";

import useHttp from "../../services/UseHttp";
import { getCurrentUser } from "../../services/CurrentUserCookieService";
import { backendUrl } from "../../utils/constants";

import LoadingSpinner from "../../components/LoadingScreen";
import AlertBox from "../../components/AlertBox";

import { FontAwesomeIcon } from "@fortawesome/react-fontawesome";
import {
    faPlus,
    faTrash,
    faCheck,
    faXmark,
    faChevronLeft,
    faChevronRight,
    faLock
} from "@fortawesome/free-solid-svg-icons";

import "./WeeklySchedule.css";

const WEEKDAYS = [
    "Niedziela",
    "Poniedziałek",
    "Wtorek",
    "Środa",
    "Czwartek",
    "Piątek",
    "Sobota"
];

const PERIODS = [
    "Poranek",
    "Przygotowanie rekreacji",
    "Popołudnie",
    "Wieczór"
];

const ROMAN_MONTHS = [
    "I", "II", "III", "IV", "V", "VI",
    "VII", "VIII", "IX", "X", "XI", "XII"
];

const addDays = (dateString: string, days: number): string => {
    const [year, month, day] = dateString.split("-").map(Number);

    const date = new Date(year, month - 1, day + days, 12);

    const newYear = date.getFullYear();
    const newMonth = String(date.getMonth() + 1).padStart(2, "0");
    const newDay = String(date.getDate()).padStart(2, "0");

    return `${newYear}-${newMonth}-${newDay}`;
};

const formatWeekRange = (startDate: string, endDate: string) => {
    const [startYear, startMonth, startDay] =
        startDate.split("-").map(Number);

    const [endYear, endMonth, endDay] =
        endDate.split("-").map(Number);

    const startMonthRoman = ROMAN_MONTHS[startMonth - 1];
    const endMonthRoman = ROMAN_MONTHS[endMonth - 1];

    if (startYear === endYear && startMonth === endMonth) {
        return `${startDay}–${endDay} ${endMonthRoman}`;
    }

    if (startYear === endYear) {
        return `${startDay} ${startMonthRoman} – ${endDay} ${endMonthRoman}`;
    }

    return `${startDay} ${startMonthRoman} ${startYear} – ${endDay} ${endMonthRoman} ${endYear}`;
};

const formatDayHeader = (date: string, dayIndex: number) => {
    const [, month, day] = date.split("-");

    return {
        name: WEEKDAYS[dayIndex],
        date: `${day}.${month}`
    };
};

const getWeekDates = (startDate: string) => {
    return Array.from(
        { length: 7 },
        (_, index) => addDays(startDate, index)
    );
};

const getCellKey = (date: string, pora: number) =>
    `${date}-${pora}`;

const WeeklySchedule: React.FC = () => {
    const currentUser = getCurrentUser();
    const currentUserId = currentUser?.id;

    const canSignUp = Boolean(
        currentUser?.roles?.some(role => role.name === "Brat")
        && !currentUser?.roles?.some(role => role.name === "ROLE_GUEST")
    );

    const [data, setData] = useState<SalkaWeeklyPageDTO | null>(null);
    const [notice, setNotice] = useState<string | null>(null);

    const [activeAssignmentCell, setActiveAssignmentCell] =
        useState<string | null>(null);

    const [selectedUserIds, setSelectedUserIds] =
        useState<Record<string, string>>({});

    const {
        error: loadError,
        loading: loadLoading,
        request: loadRequest
    } = useHttp(
        `${backendUrl}/api/salka/weekly`,
        "GET"
    );

    const {
        error: mutationError,
        loading: mutationLoading,
        request: mutationRequest
    } = useHttp<SalkaWeeklyDutyAssignmentDTO | null>(
        `${backendUrl}/api/salka/weekly`,
        "PUT"
    );

    const loadData = useCallback((weekStart?: string) => {
        const url = weekStart
            ? `${backendUrl}/api/salka/weekly?weekStart=${weekStart}`
            : `${backendUrl}/api/salka/weekly`;

        loadRequest(
            null,
            (response: SalkaWeeklyPageDTO) => {
                setData(response);
                setActiveAssignmentCell(null);
            },
            false,
            url,
            "GET"
        );
    }, [loadRequest]);

    useEffect(() => {
        loadData();
    }, [loadData]);

    const assignDuty = (
        week: SalkaWeeklyWeek,
        date: string,
        pora: number,
        selectedUserId?: number
    ) => {
        if (!data) {
            return;
        }

        let requestData: SalkaWeeklyDutyAssignmentDTO = {};

        if (data.canManage) {
            if (!selectedUserId) {
                return;
            }

            requestData = {
                userId: selectedUserId
            };
        }

        setNotice(null);

        mutationRequest(
            requestData,
            () => {
                setNotice("Zapisano dyżur.");
                setActiveAssignmentCell(null);
                loadData(week.startDate);
            },
            false,
            `${backendUrl}/api/salka/weekly/${date}/${pora}`,
            "PUT"
        );
    };

    const removeDuty = (
        week: SalkaWeeklyWeek,
        date: string,
        pora: number
    ) => {
        setNotice(null);

        mutationRequest(
            null,
            () => {
                setNotice("Usunięto wpis z grafiku.");
                loadData(week.startDate);
            },
            false,
            `${backendUrl}/api/salka/weekly/${date}/${pora}`,
            "DELETE"
        );
    };

    const openAssignmentEditor = (
        week: SalkaWeeklyWeek,
        date: string,
        pora: number
    ) => {
        const key = getCellKey(date, pora);

        if (activeAssignmentCell === key) {
            setActiveAssignmentCell(null);
            return;
        }

        setActiveAssignmentCell(key);

        setSelectedUserIds(previous => ({
            ...previous,
            [key]: previous[key] ?? String(week.brothers[0]?.userId ?? "")
        }));
    };

    if (loadLoading && data === null) {
        return <LoadingSpinner />;
    }

    const displayedError = loadError || mutationError;

    return (
        <div className="salka-weekly">
            {displayedError && (
                <AlertBox
                    text={displayedError}
                    type="danger"
                    width="100%"
                />
            )}

            {notice && (
                <AlertBox
                    text={notice}
                    type="success"
                    width="100%"
                />
            )}

            {data && data.weeks.length === 0 && (
                <p className="text-center text-muted mt-4">
                    Nie jesteś przypisany do żadnego tygodnia dyżurów.
                </p>
            )}

            {data?.weeks.map(week => {
                const dates = getWeekDates(week.startDate);

                const dutiesByCell = new Map<string, SalkaWeeklyDuty>(
                    week.duties.map(duty => [
                        getCellKey(duty.date, duty.pora),
                        duty
                    ])
                );

                const canSelfAssign =
                    canSignUp
                    && week.brothers.some(
                        brother => brother.userId === currentUserId
                    );

                return (
                    <section
                        className="salka-weekly-week"
                        key={week.startDate}
                    >
                        <div className="salka-weekly-header">
                            {data.canManage && (
                                <button
                                    type="button"
                                    className="btn btn-primary salka-weekly-nav-button"
                                    disabled={loadLoading}
                                    onClick={() =>
                                        loadData(addDays(week.startDate, -7))
                                    }
                                    title="Poprzedni tydzień"
                                    aria-label="Poprzedni tydzień"
                                >
                                    <FontAwesomeIcon icon={faChevronLeft} />
                                </button>
                            )}

                            <h1 className="entity-header">
                                {formatWeekRange(
                                    week.startDate,
                                    week.endDate
                                )}
                            </h1>

                            {data.canManage && (
                                <button
                                    type="button"
                                    className="btn btn-primary salka-weekly-nav-button"
                                    disabled={loadLoading}
                                    onClick={() =>
                                        loadData(addDays(week.startDate, 7))
                                    }
                                    title="Następny tydzień"
                                    aria-label="Następny tydzień"
                                >
                                    <FontAwesomeIcon icon={faChevronRight} />
                                </button>
                            )}
                        </div>

                        <div className="salka-weekly-table-wrapper">
                            <table className="table table-rounded salka-weekly-table">
                                <thead>
                                    <tr>
                                        <th scope="col">Dzień</th>

                                        {dates.map((date, dayIndex) => {
                                            const header = formatDayHeader(date, dayIndex);

                                            return (
                                                <th scope="col" key={date}>
                                                    <div className="salka-weekly-day-name">
                                                        {header.name}
                                                    </div>
                                                    <div className="salka-weekly-day-date">
                                                        {header.date}
                                                    </div>
                                                </th>
                                            );
                                        })}
                                    </tr>
                                </thead>

                                <tbody>
                                    {PERIODS.map((period, pora) => (
                                        <tr key={pora}>
                                            <th
                                                scope="row"
                                                className="salka-weekly-period"
                                            >
                                                {period}
                                            </th>

                                            {dates.map((date, dayIndex) => {
                                                const key = getCellKey(date, pora);
                                                const duty = dutiesByCell.get(key);

                                                const isBlocked =
                                                    dayIndex === 6 && pora === 3;

                                                const isEditorOpen =
                                                    activeAssignmentCell === key;

                                                const canRemove =
                                                    duty !== undefined
                                                    && (
                                                        data.canManage
                                                        || duty.userId === currentUserId
                                                    );

                                                return (
                                                    <td
                                                        key={key}
                                                        className={
                                                            isBlocked
                                                                ? "salka-weekly-cell salka-weekly-cell-blocked"
                                                                : "salka-weekly-cell"
                                                        }
                                                    >
                                                        {isBlocked ? (
                                                            <span
                                                                className="salka-weekly-blocked-label"
                                                                title="Sobota wieczorem jest zablokowana"
                                                            >
                                                                <FontAwesomeIcon icon={faLock} />
                                                            </span>
                                                        ) : duty ? (
                                                            canRemove ? (
                                                                <button
                                                                    type="button"
                                                                    className="salka-weekly-cell-content salka-weekly-cell-remove"
                                                                    disabled={mutationLoading}
                                                                    onClick={() =>
                                                                        removeDuty(
                                                                            week,
                                                                            date,
                                                                            pora
                                                                        )
                                                                    }
                                                                    title="Kliknij, aby usunąć wpis"
                                                                    aria-label={`Usuń dyżur: ${duty.name} ${duty.surname}`}
                                                                >
                                                                    <span className="salka-weekly-cell-name">
                                                                        {duty.name} {duty.surname}
                                                                    </span>

                                                                    <FontAwesomeIcon
                                                                        icon={faTrash}
                                                                        className="salka-weekly-cell-trash"
                                                                    />
                                                                </button>
                                                            ) : (
                                                                <div className="salka-weekly-cell-content">
                                                                    <span className="salka-weekly-cell-name">
                                                                        {duty.name} {duty.surname}
                                                                    </span>
                                                                </div>
                                                            )
                                                        ) : isEditorOpen && data.canManage ? (
                                                            <div className="salka-weekly-editor">
                                                                <select
                                                                    className="form-select form-select-sm"
                                                                    value={
                                                                        selectedUserIds[key] ?? ""
                                                                    }
                                                                    onChange={event =>
                                                                        setSelectedUserIds(previous => ({
                                                                            ...previous,
                                                                            [key]: event.target.value
                                                                        }))
                                                                    }
                                                                    aria-label="Wybierz brata"
                                                                >
                                                                    <option value="">
                                                                        Wybierz brata
                                                                    </option>

                                                                    {week.brothers.map(brother => (
                                                                        <option
                                                                            key={brother.userId}
                                                                            value={String(brother.userId)}
                                                                        >
                                                                            {brother.name} {brother.surname}
                                                                        </option>
                                                                    ))}
                                                                </select>

                                                                <div className="salka-weekly-editor-actions">
                                                                    <button
                                                                        type="button"
                                                                        className="btn btn-success"
                                                                        disabled={
                                                                            mutationLoading
                                                                            || !selectedUserIds[key]
                                                                        }
                                                                        onClick={() =>
                                                                            assignDuty(
                                                                                week,
                                                                                date,
                                                                                pora,
                                                                                Number(selectedUserIds[key])
                                                                            )
                                                                        }
                                                                        title="Zapisz"
                                                                        aria-label="Zapisz"
                                                                    >
                                                                        <FontAwesomeIcon icon={faCheck} />
                                                                    </button>

                                                                    <button
                                                                        type="button"
                                                                        className="btn btn-outline-secondary"
                                                                        disabled={mutationLoading}
                                                                        onClick={() =>
                                                                            setActiveAssignmentCell(null)
                                                                        }
                                                                        title="Anuluj"
                                                                        aria-label="Anuluj"
                                                                    >
                                                                        <FontAwesomeIcon icon={faXmark} />
                                                                    </button>
                                                                </div>
                                                            </div>
                                                        ) : data.canManage ? (
                                                            week.brothers.length > 0 ? (
                                                                <button
                                                                    type="button"
                                                                    className="btn btn-success salka-weekly-cell-add"
                                                                    disabled={mutationLoading}
                                                                    onClick={() =>
                                                                        openAssignmentEditor(
                                                                            week,
                                                                            date,
                                                                            pora
                                                                        )
                                                                    }
                                                                    title="Przypisz brata"
                                                                    aria-label="Przypisz brata"
                                                                >
                                                                    <FontAwesomeIcon icon={faPlus} />
                                                                </button>
                                                            ) : (
                                                                <span className="text-muted">—</span>
                                                            )
                                                        ) : canSelfAssign ? (
                                                            <button
                                                                type="button"
                                                                className="btn btn-success salka-weekly-cell-add"
                                                                disabled={mutationLoading}
                                                                onClick={() =>
                                                                    assignDuty(
                                                                        week,
                                                                        date,
                                                                        pora
                                                                    )
                                                                }
                                                                title="Zapisz się na dyżur"
                                                                aria-label="Zapisz się na dyżur"
                                                            >
                                                                <FontAwesomeIcon icon={faPlus} />
                                                            </button>
                                                        ) : (
                                                            <span className="text-muted">—</span>
                                                        )}
                                                    </td>
                                                );
                                            })}
                                        </tr>
                                    ))}
                                </tbody>
                            </table>
                        </div>

                        {week.statistics.length > 0 && (
                            <section className="salka-weekly-statistics">
                                <h1 className="entity-header">Statystyki dyżurów</h1>

                                <div className="salka-weekly-statistics-wrapper">
                                    <table className="table  table-rounded table-sm mb-0 salka-weekly-statistics-table">
                                        <thead>
                                            <tr>
                                                <th scope="col">Brat</th>

                                                {week.statistics.map(stat => (
                                                    <th
                                                        scope="col"
                                                        key={stat.userId}
                                                    >
                                                        {stat.name} {stat.surname}
                                                    </th>
                                                ))}
                                            </tr>
                                        </thead>

                                        <tbody>
                                            <tr>
                                                <th scope="row">Liczba wpisów</th>

                                                {week.statistics.map(stat => (
                                                    <td
                                                        key={stat.userId}
                                                        className="text-center"
                                                    >
                                                        <span
                                                            className={
                                                                stat.count === 0
                                                                    ? "salka-weekly-stat-count salka-weekly-stat-count-zero"
                                                                    : "salka-weekly-stat-count"
                                                            }
                                                        >
                                                            {stat.count}
                                                        </span>
                                                    </td>
                                                ))}
                                            </tr>
                                        </tbody>
                                    </table>
                                </div>
                            </section>
                        )}
                    </section>
                );
            })}

            {data && data.weeks.length > 0 && (
                <section className="salka-weekly-legend">
                    <h1 className="entity-header">Legenda</h1>
                    <p className="text-muted mb-0">
                        Treść legendy dodamy później.
                    </p>
                </section>
            )}
        </div>
    );
};

export default WeeklySchedule;