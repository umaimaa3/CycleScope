import { useState } from "react";
import DailyLog from "../DailyLog";
import { formatDate } from "../../utils/dateUtils";

const buttonStyle = {
  border: "none",
  background: "#e2e8f0",
  borderRadius: "6px",
  padding: "6px 12px",
  cursor: "pointer",
};

const sectionStyle = {
  marginTop: "1rem",
  padding: "0.75rem",
  background: "white",
  borderRadius: "8px",
};

// Describes the backend's cycle information for one date
function describeDay(day) {
  if (!day || !day.phase) {
    return "No cycle information for this date.";
  }

  const parts = [day.phaseProjected ? `Estimated: ${day.phase}` : day.phase];

  if (day.periodDay) {
    parts.push(day.periodProjected ? "estimated period day" : "period day");
  }

  if (day.lateDay) {
    parts.push("period late");
  }

  return parts.join(" · ");
}

// The panel for a selected calendar date: its cycle information, period
// logging and corrections (PROJECT_SPEC.md Section 4, "Calendar" and
// "Correcting logged dates"), its energy and symptoms (today and past dates
// only), and the date's calendar events.
//
// Period actions are offered only for today and past dates. A new start is
// offered only from earliestStart (the backend's earliestNextStartDate: after
// the current period, and at least 15 days after the cycle's start); dates
// inside the current period offer only the period end, until one is logged.
// Changing a logged end means clearing it first. The backend enforces
// the same rules and its messages are shown on failure.
function DayPanel({
  date,
  today,
  day,
  activeCycle,
  earliestStart,
  events,
  dailyLogs,
  onLogStart,
  onLogEnd,
  onUndoStart,
  onClearEnd,
  onAddEvent,
  onEditEvent,
  onDeleteEvent,
}) {
  const [uncertain, setUncertain] = useState(false);
  const [newEvent, setNewEvent] = useState("");
  const [editingId, setEditingId] = useState(null);
  const [editText, setEditText] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);

  const notFuture = date <= today;
  const canLogStart = notFuture && (!activeCycle || (earliestStart != null && date >= earliestStart));
  const canLogEnd =
    notFuture &&
    activeCycle != null &&
    activeCycle.actualEndDate == null &&
    date >= activeCycle.actualStartDate;
  const isActiveStart = activeCycle != null && date === activeCycle.actualStartDate;
  const isActiveEnd = activeCycle != null && date === activeCycle.actualEndDate;

  // Runs an action, shows any backend error, and returns whether it succeeded
  async function run(action) {
    setBusy(true);
    setError(null);

    try {
      await action();
      return true;
    } catch (actionError) {
      setError(actionError.message);
      return false;
    } finally {
      setBusy(false);
    }
  }

  async function handleLogStart() {
    if (await run(() => onLogStart(date, uncertain))) {
      setUncertain(false);
    }
  }

  function handleUndoStart() {
    const confirmed = window.confirm(
      `Undo the period start on ${formatDate(date)}? ` +
        "This deletes the current cycle and reopens the previous one."
    );

    if (confirmed) {
      run(() => onUndoStart());
    }
  }

  async function handleAddEvent() {
    if (!newEvent) return;

    if (await run(() => onAddEvent(date, newEvent))) {
      setNewEvent("");
    }
  }

  async function handleSaveEdit(id) {
    if (await run(() => onEditEvent(id, editText))) {
      setEditingId(null);
      setEditText("");
    }
  }

  return (
    <div>
      <h2>{formatDate(date)}</h2>
      <p>{describeDay(day)}</p>

      {error && <p role="alert">{error}</p>}

      {(canLogStart || canLogEnd || isActiveStart || isActiveEnd) && (
        <div style={sectionStyle}>
          <h3 style={{ marginTop: 0 }}>Period</h3>

          {canLogStart && (
            <div style={{ marginBottom: "0.75rem" }}>
              <button style={buttonStyle} disabled={busy} onClick={handleLogStart}>
                Log period start
              </button>
              <label style={{ display: "block", marginTop: "0.4rem" }}>
                <input
                  type="checkbox"
                  checked={uncertain}
                  onChange={(event) => setUncertain(event.target.checked)}
                />{" "}
                I am unsure about this date
              </label>
            </div>
          )}

          {canLogEnd && (
            <div style={{ marginBottom: "0.75rem" }}>
              <button style={buttonStyle} disabled={busy} onClick={() => run(() => onLogEnd(date))}>
                Period ended on this day
              </button>
            </div>
          )}

          {isActiveStart && (
            <div style={{ marginBottom: "0.75rem" }}>
              <button style={buttonStyle} disabled={busy} onClick={handleUndoStart}>
                Undo this period start
              </button>
            </div>
          )}

          {isActiveEnd && (
            <div>
              <button style={buttonStyle} disabled={busy} onClick={() => run(() => onClearEnd())}>
                Clear this period end
              </button>
            </div>
          )}
        </div>
      )}

      {notFuture && (
        <div style={sectionStyle}>
          <DailyLog date={date} logs={dailyLogs} collapseSymptoms />
        </div>
      )}

      <div style={sectionStyle}>
        <h3 style={{ marginTop: 0 }}>Tasks</h3>

        <div style={{ display: "flex", gap: "8px" }}>
          <input
            value={newEvent}
            onChange={(event) => setNewEvent(event.target.value)}
            placeholder="Add a task..."
            aria-label="New task"
            style={{ flex: 1, padding: "0.5rem", borderRadius: "6px", border: "1px solid #ccc" }}
          />
          <button style={buttonStyle} disabled={busy} onClick={handleAddEvent}>
            Add
          </button>
        </div>

        <ul style={{ marginTop: "1rem", padding: 0, listStyle: "none" }}>
          {events.map((event) => (
            <li
              key={event.id}
              style={{
                display: "flex",
                alignItems: "flex-start",
                gap: "10px",
                marginBottom: "10px",
                padding: "8px",
                background: "#f9fafb",
                borderRadius: "8px",
              }}
            >
              {editingId === event.id ? (
                <>
                  <input
                    value={editText}
                    onChange={(changeEvent) => setEditText(changeEvent.target.value)}
                    aria-label="Edit task"
                    style={{ flex: 1, minWidth: 0, padding: "0.5rem", borderRadius: "6px", border: "1px solid #cbd5e1" }}
                  />
                  <button style={buttonStyle} disabled={busy} onClick={() => handleSaveEdit(event.id)}>
                    Save
                  </button>
                </>
              ) : (
                <>
                  <span style={{ flex: 1, wordBreak: "break-word" }}>{event.eventText}</span>
                  <button
                    style={buttonStyle}
                    aria-label={`Edit ${event.eventText}`}
                    onClick={() => {
                      setEditingId(event.id);
                      setEditText(event.eventText);
                    }}
                  >
                    ✎
                  </button>
                  <button
                    style={buttonStyle}
                    aria-label={`Delete ${event.eventText}`}
                    disabled={busy}
                    onClick={() => run(() => onDeleteEvent(event.id))}
                  >
                    ×
                  </button>
                </>
              )}
            </li>
          ))}
        </ul>
      </div>
    </div>
  );
}

export default DayPanel;
