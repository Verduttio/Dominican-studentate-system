import React, { useCallback, useEffect, useState } from "react";
import {
    SalkaSemesterPageDTO,
    SalkaSemesterWeek
} from "../../models/Interfaces";
import useHttp from "../../services/UseHttp";
import { getCurrentUser } from "../../services/CurrentUserCookieService";
import { backendUrl } from "../../utils/constants";
import LoadingSpinner from "../../components/LoadingScreen";
import AlertBox from "../../components/AlertBox";
import "./SalkaPage.css";
import { FontAwesomeIcon } from "@fortawesome/react-fontawesome";
import {
    faPlus,
    faMinus,
    faBan,
    faUserPlus,
    faTrash
} from "@fortawesome/free-solid-svg-icons";
import WeeklySchedule from "./WeeklySchedule";

type SalkaView = "semester" | "weekly";

const ROMAN_MONTHS = [
    "I", "II", "III", "IV", "V", "VI",
    "VII", "VIII", "IX", "X", "XI", "XII"
];

const formatWeekRange = (startDate: string, endDate: string) => {
    const [startYear, startMonth, startDay] =
        startDate.split("-").map(Number);

    const [endYear, endMonth, endDay] =
        endDate.split("-").map(Number);

    const startMonthRoman = ROMAN_MONTHS[startMonth - 1];
    const endMonthRoman = ROMAN_MONTHS[endMonth - 1];

    if (startYear === endYear && startMonth === endMonth) {
        return `${startDay} - ${endDay} ${endMonthRoman}`;
    }

    return `${startDay} ${startMonthRoman} - ${endDay} ${endMonthRoman}`;
};

const SalkaPage: React.FC = () => {
    const [data, setData] = useState<SalkaSemesterPageDTO | null>(null);

    const [activeView, setActiveView] =
        useState<SalkaView>("semester");

    const [semesterStartDraft, setSemesterStartDraft] = useState("");
    const [semesterEndDraft, setSemesterEndDraft] = useState("");

    const [notice, setNotice] = useState<string | null>(null);

    const [activeAdminAssignmentWeek, setActiveAdminAssignmentWeek] =
        useState<string | null>(null);

    const currentUser = getCurrentUser();
    const currentUserId = currentUser?.id;

    const canSignUp = Boolean(
        currentUser?.roles?.some(role => role.name === "Brat")
        && !currentUser?.roles?.some(role => role.name === "ROLE_GUEST")
    );

    const {
        error: loadError,
        loading,
        request: loadRequest
    } = useHttp(
        `${backendUrl}/api/salka/semester`,
        "GET"
    );

    const {
        error: signupError,
        loading: signupLoading,
        request: signupRequest
    } = useHttp<null>(
        `${backendUrl}/api/salka/semester`,
        "POST"
    );

    const {
        error: datesError,
        loading: datesLoading,
        request: updateDatesRequest
    } = useHttp<{
        startDate: string;
        endDate: string;
    }>(
        `${backendUrl}/api/salka/semester/dates`,
        "PUT"
    );

    const loadData = useCallback(() => {
        loadRequest(null, (response: SalkaSemesterPageDTO) => {
            setData(response);
            setSemesterStartDraft(response.semesterStart ?? "");
            setSemesterEndDraft(response.semesterEnd ?? "");
        });
    }, [loadRequest]);

    useEffect(() => {
        loadData();
    }, [loadData]);

    const toggleSignup = (week: SalkaSemesterWeek) => {
        if (!currentUserId) {
            return;
        }

        const isAssigned = week.brothers.some(
            brother => brother.userId === currentUserId
        );

        if (!isAssigned && (!canSignUp || week.brothers.length >= 3)) {
            return;
        }

        setNotice(null);

        signupRequest(
            null,
            () => {
                setNotice(
                    isAssigned
                        ? "Wypisano Cię z dyżuru."
                        : "Zapisano Cię na dyżur."
                );

                loadData();
            },
            false,
            `${backendUrl}/api/salka/semester/${week.startDate}/signup`,
            isAssigned ? "DELETE" : "POST"
        );
    };

    const {
        error: adminAssignmentError,
        loading: adminAssignmentLoading,
        request: adminAssignmentRequest
    } = useHttp<null>(
        `${backendUrl}/api/salka/semester`,
        "POST"
    );

    const assignBrotherToWeek = (
        week: SalkaSemesterWeek,
        userId: number
    ) => {
        setNotice(null);

        adminAssignmentRequest(
            null,
            () => {
                setNotice("Przypisano brata do dyżuru.");
                setActiveAdminAssignmentWeek(null);
                loadData();
            },
            false,
            `${backendUrl}/api/salka/semester/${week.startDate}/brothers/${userId}`,
            "POST"
        );
    };

    const removeBrotherFromWeek = (
        week: SalkaSemesterWeek,
        userId: number
    ) => {
        setNotice(null);

        adminAssignmentRequest(
            null,
            () => {
                setNotice("Usunięto brata z dyżuru.");
                setActiveAdminAssignmentWeek(null);
                loadData();
            },
            false,
            `${backendUrl}/api/salka/semester/${week.startDate}/brothers/${userId}`,
            "DELETE"
        );
    };

    const saveSemesterDates = (
        event: React.FormEvent<HTMLFormElement>
    ) => {
        event.preventDefault();

        if (!semesterStartDraft || !semesterEndDraft) {
            return;
        }

        setNotice(null);

        updateDatesRequest(
            {
                startDate: semesterStartDraft,
                endDate: semesterEndDraft
            },
            () => {
                setNotice("Zapisano zakres semestru.");
                loadData();
            },
            false,
            `${backendUrl}/api/salka/semester/dates`,
            "PUT"
        );
    };

    if (loading && data === null) {
        return <LoadingSpinner />;
    }

    const displayedError =
        loadError || signupError || datesError || adminAssignmentError;

    return (
        <div className="salka-page">
            <h1 className="entity-header">Salka</h1>

            <div className="salka-view-switch">
                <button
                    type="button"
                    className={
                        activeView === "semester"
                            ? "btn btn-primary"
                            : "btn btn-outline-primary"
                    }
                    aria-pressed={activeView === "semester"}
                    onClick={() => setActiveView("semester")}
                >
                    Grafik semestralny
                </button>

                <button
                    type="button"
                    className={
                        activeView === "weekly"
                            ? "btn btn-primary"
                            : "btn btn-outline-primary"
                    }
                    aria-pressed={activeView === "weekly"}
                    onClick={() => setActiveView("weekly")}
                >
                    Grafik tygodniowy
                </button>
            </div>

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

            {activeView === "semester" && data && (
                <>
                    {data.canManage && (
                        <section className="salka-settings">
                            <h4>Zakres semestru</h4>

                            <form
                                className="salka-dates-form"
                                onSubmit={saveSemesterDates}
                            >
                                <div className="salka-date-field">
                                    <label htmlFor="salka-semester-start">
                                        Pierwsza niedziela
                                    </label>

                                    <input
                                        id="salka-semester-start"
                                        className="form-control"
                                        type="date"
                                        value={semesterStartDraft}
                                        onChange={event =>
                                            setSemesterStartDraft(
                                                event.target.value
                                            )
                                        }
                                        required
                                    />
                                </div>

                                <div className="salka-date-field">
                                    <label htmlFor="salka-semester-end">
                                        Ostatnia niedziela
                                    </label>

                                    <input
                                        id="salka-semester-end"
                                        className="form-control"
                                        type="date"
                                        value={semesterEndDraft}
                                        onChange={event =>
                                            setSemesterEndDraft(
                                                event.target.value
                                            )
                                        }
                                        required
                                    />
                                </div>

                                <button
                                    type="submit"
                                    className="btn btn-success"
                                    disabled={
                                        datesLoading
                                        || !semesterStartDraft
                                        || !semesterEndDraft
                                    }
                                >
                                    {datesLoading
                                        ? "Zapisywanie..."
                                        : "Zapisz zakres"}
                                </button>
                            </form>
                        </section>
                    )}

                    {!data.semesterStart || !data.semesterEnd ? (
                        <p className="text-center text-muted mt-4">
                            Grafik semestralny nie został jeszcze
                            skonfigurowany.
                        </p>
                    ) : (
                        <>
                            <div className="salka-weeks-grid">
                                {data.weeks.map(week => {
                                    const isAssigned = week.brothers.some(
                                        brother =>
                                            brother.userId === currentUserId
                                    );

                                    const isFull =
                                        week.brothers.length >= 3;

                                    const signupDisabled =
                                        signupLoading
                                        || (
                                            !isAssigned
                                            && (!canSignUp || isFull)
                                        );

                                    const numberOfRows = Math.max(3, week.brothers.length);

                                    const availableBrothers = data.statistics.filter(
                                        brother =>
                                            !week.brothers.some(
                                                assigned => assigned.userId === brother.userId
                                            )
                                    );

                                    return (
                                        <article
                                            className={`salka-week-card ${
                                                activeAdminAssignmentWeek === week.startDate
                                                    ? "salka-week-card-dropdown-open"
                                                    : ""
                                            }`}
                                            key={week.startDate}
                                        >
                                            <div className="salka-week-table-wrapper">
                                                <table className="table salka-week-table">
                                                    <tbody>
                                                        <tr>
                                                            <th>
                                                                {formatWeekRange(
                                                                    week.startDate,
                                                                    week.endDate
                                                                )}
                                                            </th>
                                                        </tr>

                                                        {Array.from({
                                                            length: numberOfRows
                                                        }).map((_, index) => {
                                                            const brother = week.brothers[index];

                                                            const isLastRow = index === numberOfRows - 1;

                                                            return (
                                                                <tr
                                                                    key={
                                                                        brother?.userId
                                                                        ?? `${week.startDate}-${index}`
                                                                    }
                                                                >
                                                                    <td
                                                                        className={
                                                                            isLastRow
                                                                                ? "salka-week-last-cell"
                                                                                : "text-center align-middle"
                                                                        }
                                                                    >
                                                                        <div className={
                                                                            data.canManage && brother
                                                                                ? "salka-week-brother-entry"
                                                                                : ""
                                                                        }>
                                                                            <span className="salka-week-brother-name">
                                                                                {brother
                                                                                    ? `${brother.name} ${brother.surname}`
                                                                                    : "—"}
                                                                            </span>

                                                                            {data.canManage && brother && (
                                                                                <button
                                                                                    type="button"
                                                                                    className="btn btn-outline-danger salka-week-brother-remove"
                                                                                    disabled={adminAssignmentLoading}
                                                                                    onClick={() =>
                                                                                        removeBrotherFromWeek(
                                                                                            week,
                                                                                            brother.userId
                                                                                        )
                                                                                    }
                                                                                    title="Usuń brata z dyżuru"
                                                                                    aria-label={`Usuń ${brother.name} ${brother.surname} z dyżuru`}
                                                                                >
                                                                                    <FontAwesomeIcon icon={faTrash} />
                                                                                </button>
                                                                            )}
                                                                        </div>

                                                                        {isLastRow && (
                                                                            <div className="salka-week-action">
                                                                                {data.canManage ? (
                                                                                    <>
                                                                                        <button
                                                                                            type="button"
                                                                                            className="btn btn-primary"
                                                                                            disabled={adminAssignmentLoading}
                                                                                            onClick={() =>
                                                                                                setActiveAdminAssignmentWeek(previous =>
                                                                                                    previous === week.startDate
                                                                                                        ? null
                                                                                                        : week.startDate
                                                                                                )
                                                                                            }
                                                                                            title="Dodaj brata do dyżuru"
                                                                                            aria-label="Dodaj brata do dyżuru"
                                                                                        >
                                                                                            <FontAwesomeIcon icon={faUserPlus} />
                                                                                        </button>

                                                                                        {activeAdminAssignmentWeek === week.startDate && (
                                                                                            <div className="salka-semester-user-dropdown">
                                                                                                {availableBrothers.length > 0 ? (
                                                                                                    availableBrothers.map(brother => (
                                                                                                        <button
                                                                                                            key={brother.userId}
                                                                                                            type="button"
                                                                                                            className="salka-semester-user-option"
                                                                                                            disabled={adminAssignmentLoading}
                                                                                                            onClick={() =>
                                                                                                                assignBrotherToWeek(
                                                                                                                    week,
                                                                                                                    brother.userId
                                                                                                                )
                                                                                                            }
                                                                                                        >
                                                                                                            {brother.name} {brother.surname}
                                                                                                        </button>
                                                                                                    ))
                                                                                                ) : (
                                                                                                    <div className="salka-semester-user-empty">
                                                                                                        Wszyscy bracia są już przypisani.
                                                                                                    </div>
                                                                                                )}
                                                                                            </div>
                                                                                        )}
                                                                                    </>
                                                                                ) : (
                                                                                    <button
                                                                                        type="button"
                                                                                        className={
                                                                                            isAssigned
                                                                                                ? "btn btn-danger"
                                                                                                : isFull
                                                                                                    ? "btn btn-warning"
                                                                                                    : "btn btn-success"
                                                                                        }
                                                                                        disabled={
                                                                                            signupLoading
                                                                                            || (
                                                                                                !isAssigned
                                                                                                && (!canSignUp || isFull)
                                                                                            )
                                                                                        }
                                                                                        onClick={() => toggleSignup(week)}
                                                                                        title={
                                                                                            isAssigned
                                                                                                ? "Wypisz się z dyżuru"
                                                                                                : isFull
                                                                                                    ? "Komplet — nie można się zapisać"
                                                                                                    : "Zapisz się na dyżur"
                                                                                        }
                                                                                        aria-label={
                                                                                            isAssigned
                                                                                                ? "Wypisz się z dyżuru"
                                                                                                : isFull
                                                                                                    ? "Komplet — nie można się zapisać"
                                                                                                    : "Zapisz się na dyżur"
                                                                                        }
                                                                                    >
                                                                                        <FontAwesomeIcon
                                                                                            icon={
                                                                                                isAssigned
                                                                                                    ? faMinus
                                                                                                    : isFull
                                                                                                        ? faBan
                                                                                                        : faPlus
                                                                                            }
                                                                                        />
                                                                                    </button>
                                                                                )}
                                                                            </div>
                                                                        )}

                                                                    </td>
                                                                </tr>
                                                            );
                                                        })}
                                                    </tbody>
                                                </table>
                                            </div>
                                        </article>
                                    );
                                })}
                            </div>

                            <section className="salka-statistics">
                                <h3>Statystyki zapisów semestralnych</h3>

                                {data.statistics.length === 0 ? (
                                    <p className="text-muted">
                                        Brak aktywnych Braci do wyświetlenia.
                                    </p>
                                ) : (
                                    <div className="table-responsive salka-statistics-table-wrapper">
                                        <table className="table table-hover table-striped table-rounded table-shadow table-bordered mb-0">
                                            <thead className="table-dark">
                                                <tr>
                                                    <th>Brat</th>
                                                    <th className="text-center">
                                                        Liczba dyżurów
                                                    </th>
                                                </tr>
                                            </thead>

                                            <tbody>
                                                {data.statistics.map(stat => (
                                                    <tr key={stat.userId}>
                                                        <td>
                                                            {stat.name} {stat.surname}
                                                        </td>

                                                        <td className="text-center">
                                                            <span
                                                                className={`salka-stat-count ${
                                                                    stat.count === 0 ? "salka-stat-count-zero" : ""
                                                                }`}
                                                            >
                                                                {stat.count}
                                                            </span>
                                                        </td>
                                                    </tr>
                                                ))}
                                            </tbody>
                                        </table>
                                    </div>
                                )}
                            </section>
                        </>
                    )}
                </>
            )}

            {activeView === "weekly" && (
                <WeeklySchedule />
            )}
        </div>
    );
};

export default SalkaPage;