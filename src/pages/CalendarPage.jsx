import { useEffect, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { phaseInfo } from "../data/phaseInfo";
import DayPanel from "../components/calendar/DayPanel";
import { addDays, parseIsoDate, toIsoDate } from "../utils/dateUtils";
import { getPrediction } from "../services/predictionService";
import { getCalendarDays } from "../services/calendarDayService";
import {
  clearPeriodEnd,
  getAllCycles,
  getCurrentCycle,
  recordPeriodEnd,
  recordPeriodStart,
  undoLatestPeriodStart,
} from "../services/cycleHistoryService";
import {
  addCalendarEvent,
  deleteCalendarEvent,
  getCalendarEvents,
  updateCalendarEvent,
} from "../services/calendarService";

const WEEKDAYS = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"];

// Confirmed phases use full colours; projected phases use lighter ones
const PHASE_COLORS = {
  Menstrual: { confirmed: "#fcd5ce", projected: "#fdeeeb" },
  Follicular: { confirmed: "#d0f4de", projected: "#ecfbf2" },
  Ovulation: { confirmed: "#fff3b0", projected: "#fffadf" },
  Luteal: { confirmed: "#e4c1f9", projected: "#f4e6fc" },
};

const PERIOD_BORDER = "#e11d48";

function phaseColor(phase, projected) {
  const colors = PHASE_COLORS[phase];
  if (!colors) return "#f1f5f9";
  return projected ? colors.projected : colors.confirmed;
}

// A solid outline marks a confirmed period day, a dashed one an estimated period day
function periodOutline(day) {
  if (!day?.periodDay) return "2px solid transparent";
  return `2px ${day.periodProjected ? "dashed" : "solid"} ${PERIOD_BORDER}`;
}

// Months are compared as year * 12 + month
function monthNumber(date) {
  return date.getFullYear() * 12 + date.getMonth();
}

function firstOfMonth(date) {
  return new Date(date.getFullYear(), date.getMonth(), 1);
}

// The 42 days (six weeks, Sunday first) shown for a month
function gridStartFor(monthStart) {
  return addDays(monthStart, -monthStart.getDay());
}

const GRID_DAYS = 42;

function CalendarPage() {
  const [searchParams] = useSearchParams();
  const today = toIsoDate(new Date());

  // ?date=YYYY-MM-DD selects a date, as used by the Dashboard's "Log period" button
  const [selectedDate, setSelectedDate] = useState(searchParams.get("date") || today);
  const [monthStart, setMonthStart] = useState(firstOfMonth(parseIsoDate(selectedDate)));

  const [prediction, setPrediction] = useState(null);
  const [activeCycle, setActiveCycle] = useState(null);
  const [cycles, setCycles] = useState([]);
  const [events, setEvents] = useState([]);
  const [days, setDays] = useState({});
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(null);
  const [daysError, setDaysError] = useState(null);

  // Incremented after a period change, to reload cycle data and calendar days
  const [reloadCount, setReloadCount] = useState(0);

  const gridStart = gridStartFor(monthStart);
  const gridStartKey = toIsoDate(gridStart);
  const gridEndKey = toIsoDate(addDays(gridStart, GRID_DAYS - 1));

  useEffect(() => {
    async function loadData() {
      try {
        const [loadedPrediction, loadedActiveCycle, loadedCycles, loadedEvents] =
          await Promise.all([
            getPrediction(),
            getCurrentCycle(),
            getAllCycles(),
            getCalendarEvents(),
          ]);

        setPrediction(loadedPrediction);
        setActiveCycle(loadedActiveCycle);
        setCycles(loadedCycles);
        setEvents(loadedEvents);
        setLoadError(null);
      } catch (error) {
        setLoadError(error.message);
      } finally {
        setLoading(false);
      }
    }

    loadData();
  }, [reloadCount]);

  useEffect(() => {
    async function loadDays() {
      try {
        const loadedDays = await getCalendarDays(gridStartKey, gridEndKey);
        setDays(Object.fromEntries(loadedDays.map((day) => [day.date, day])));
        setDaysError(null);
      } catch (error) {
        setDaysError(error.message);
      }
    }

    loadDays();
  }, [gridStartKey, gridEndKey, reloadCount]);

  if (loading) {
    return <p style={{ padding: "2rem" }}>Loading calendar...</p>;
  }

  if (loadError && !prediction) {
    return (
      <div style={{ padding: "2rem" }}>
        <h1>Calendar</h1>
        <p role="alert">Could not load your calendar: {loadError}</p>
      </div>
    );
  }

  // Navigation runs from the month of the first logged cycle (or the setup
  // date with no history) to the month of the last projected period end
  const firstStart = cycles.length > 0
    ? cycles.map((cycle) => cycle.actualStartDate).sort()[0]
    : prediction.cycleStartDate;
  const lastProjection = prediction.projections[prediction.projections.length - 1];

  const minMonth = Math.min(monthNumber(parseIsoDate(firstStart)), monthNumber(parseIsoDate(today)));
  const maxMonth = Math.max(
    lastProjection ? monthNumber(parseIsoDate(lastProjection.periodEndDate)) : 0,
    monthNumber(parseIsoDate(today))
  );
  const currentMonth = monthNumber(monthStart);

  function showMonth(offset) {
    setMonthStart(new Date(monthStart.getFullYear(), monthStart.getMonth() + offset, 1));
  }

  function reload() {
    setReloadCount((count) => count + 1);
  }

  // Period changes reload everything that depends on cycle history
  async function handleLogStart(date, uncertain) {
    await recordPeriodStart(date, uncertain);
    reload();
  }

  async function handleLogEnd(date) {
    await recordPeriodEnd(activeCycle.id, date);
    reload();
  }

  async function handleUndoStart() {
    await undoLatestPeriodStart(activeCycle.id);
    reload();
  }

  async function handleClearEnd() {
    await clearPeriodEnd(activeCycle.id);
    reload();
  }

  async function handleAddEvent(date, text) {
    const saved = await addCalendarEvent(date, text);
    setEvents((current) => [...current, saved]);
  }

  async function handleEditEvent(id, text) {
    const updated = await updateCalendarEvent(id, text);
    setEvents((current) => current.map((event) => (event.id === id ? updated : event)));
  }

  async function handleDeleteEvent(id) {
    await deleteCalendarEvent(id);
    setEvents((current) => current.filter((event) => event.id !== id));
  }

  const gridDates = Array.from({ length: GRID_DAYS }, (_, i) => toIsoDate(addDays(gridStart, i)));
  const eventsOn = (date) => events.filter((event) => event.eventDate === date);

  const monthLabel = monthStart.toLocaleString("en-US", { month: "long", year: "numeric" });

  return (
    <div style={{ padding: "2rem" }}>
      <h1>Calendar</h1>

      {prediction.projectionsHidden && (
        <p role="status" style={{ padding: "0.75rem", background: "#ede9fe", borderRadius: "8px" }}>
          Your period is late, so no estimates are shown. Log your period when it starts.
        </p>
      )}

      {loadError && <p role="alert">Could not reload your calendar: {loadError}</p>}
      {daysError && <p role="alert">Could not load cycle information: {daysError}</p>}

      <div style={{ display: "flex", gap: "2rem", alignItems: "flex-start", marginTop: "1.5rem", flexWrap: "wrap" }}>

        {/* Calendar */}
        <div style={{ flex: "3", minWidth: "320px" }}>
          <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between" }}>
            <button onClick={() => showMonth(-1)} disabled={currentMonth <= minMonth} aria-label="Previous month">
              ‹
            </button>
            <h2 style={{ margin: 0 }}>{monthLabel}</h2>
            <button onClick={() => showMonth(1)} disabled={currentMonth >= maxMonth} aria-label="Next month">
              ›
            </button>
          </div>

          <div
            style={{
              display: "grid",
              gridTemplateColumns: "repeat(7, 1fr)",
              gap: "10px",
              marginTop: "1.5rem",
              textAlign: "center",
              fontWeight: "bold",
            }}
          >
            {WEEKDAYS.map((weekday) => (
              <div key={weekday}>{weekday}</div>
            ))}
          </div>

          <div style={{ display: "grid", gridTemplateColumns: "repeat(7, 1fr)", gap: "10px", marginTop: "10px" }}>
            {gridDates.map((date) => {
              const day = days[date];
              const inMonth = parseIsoDate(date).getMonth() === monthStart.getMonth();
              const dayEvents = eventsOn(date);

              return (
                <div
                  key={date}
                  data-testid={`day-${date}`}
                  onClick={() => setSelectedDate(date)}
                  style={{
                    cursor: "pointer",
                    padding: "8px",
                    borderRadius: "8px",
                    textAlign: "left",
                    minHeight: "70px",
                    background: phaseColor(day?.phase, day?.phaseProjected),
                    border: periodOutline(day),
                    boxShadow: selectedDate === date ? "0 0 0 2px rgba(0, 0, 0, 0.55)" : "none",
                    opacity: inMonth ? 1 : 0.45,
                  }}
                >
                  <strong>{parseIsoDate(date).getDate()}</strong>
                  {date === today && <span style={{ fontSize: "0.7rem" }}> Today</span>}

                  {day?.phase && (
                    <div style={{ fontSize: "0.75rem", fontStyle: day.phaseProjected ? "italic" : "normal" }}>
                      {day.phase}
                    </div>
                  )}

                  {day?.lateDay && <div style={{ fontSize: "0.7rem", fontWeight: "600" }}>Late</div>}

                  <ul style={{ marginTop: "4px", padding: 0, listStyle: "none", fontSize: "0.7rem" }}>
                    {dayEvents.slice(0, 2).map((event) => (
                      <li key={event.id} style={{ wordBreak: "break-word", lineHeight: "1.2" }}>
                        • {event.eventText}
                      </li>
                    ))}
                    {dayEvents.length > 2 && <li>...</li>}
                  </ul>
                </div>
              );
            })}
          </div>
        </div>

        {/* Selected date */}
        <div style={{ flex: "0.8", minWidth: "260px", background: "#f9fafb", padding: "1rem", borderRadius: "12px" }}>
          <DayPanel
            key={selectedDate}
            date={selectedDate}
            today={today}
            day={days[selectedDate]}
            activeCycle={activeCycle}
            earliestStart={prediction.earliestNextStartDate}
            events={eventsOn(selectedDate)}
            onLogStart={handleLogStart}
            onLogEnd={handleLogEnd}
            onUndoStart={handleUndoStart}
            onClearEnd={handleClearEnd}
            onAddEvent={handleAddEvent}
            onEditEvent={handleEditEvent}
            onDeleteEvent={handleDeleteEvent}
          />
        </div>
      </div>

      {/* Legend */}
      <div style={{ marginTop: "2rem", padding: "1.5rem", background: "#f8fafc", borderRadius: "16px" }}>
        <h2 style={{ marginBottom: "1rem" }}>Calendar Guide</h2>

        <div style={{ display: "flex", flexWrap: "wrap", gap: "1.5rem", marginBottom: "1rem", fontSize: "0.9rem" }}>
          <span>
            <span style={{ display: "inline-block", width: "14px", height: "14px", border: `2px solid ${PERIOD_BORDER}`, borderRadius: "3px", verticalAlign: "middle" }} />{" "}
            Logged period day
          </span>
          <span>
            <span style={{ display: "inline-block", width: "14px", height: "14px", border: `2px dashed ${PERIOD_BORDER}`, borderRadius: "3px", verticalAlign: "middle" }} />{" "}
            Estimated period day
          </span>
          <span>Lighter colours and <em>italic</em> phase names are estimates</span>
          <span><strong>Late</strong>: after the expected period date</span>
        </div>

        <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(200px, 1fr))", gap: "1rem" }}>
          {Object.entries(phaseInfo).map(([phase, info]) => (
            <div
              key={phase}
              style={{ padding: "1rem", borderRadius: "12px", background: "white", border: `3px solid ${phaseColor(phase, false)}` }}
            >
              <div style={{ display: "flex", alignItems: "center", gap: "8px" }}>
                <div style={{ width: "12px", height: "12px", borderRadius: "50%", background: phaseColor(phase, false) }} />
                <strong>{phase}</strong>
              </div>
              <p style={{ marginTop: "0.5rem", fontSize: "0.9rem" }}>{info.message}</p>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}

export default CalendarPage;
