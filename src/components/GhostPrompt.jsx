import { useEffect, useState } from "react";
import {
  getCurrentCycle,
  recordPeriodEnd,
  recordPeriodStart,
  recordStillLate,
} from "../services/cycleHistoryService";
import { toIsoDate } from "../utils/dateUtils";

// Formats a backend "YYYY-MM-DD" date as MM/DD/YYYY
function formatDate(dateString) {
  const [year, month, day] = dateString.split("-");
  return `${month}/${day}/${year}`;
}

// The day after a "YYYY-MM-DD" date, as "YYYY-MM-DD"
function nextDay(dateString) {
  const [year, month, day] = dateString.split("-").map(Number);
  return toIsoDate(new Date(year, month - 1, day + 1));
}

const boxStyle = {
  marginTop: "1rem",
  padding: "1rem",
  borderRadius: "10px",
  background: "#ede9fe",
};

const buttonStyle = {
  marginRight: "0.5rem",
  marginTop: "0.5rem",
  padding: "0.5rem 0.9rem",
  borderRadius: "10px",
  border: "none",
  background: "#d8b4fe",
  fontWeight: "600",
  cursor: "pointer",
};

// Shown on the Dashboard while the backend reports ghostPromptDue
// (PROJECT_SPEC.md Section 4, "Ghost prompt and late-cycle corrections").
//
// "It's still late" records the answer. "It started" asks for the late
// cycle's missing period end first (a period end can only be recorded for the
// active cycle), then for the new period start. onChange is called after
// anything is saved, so the Dashboard can reload the prediction.
function GhostPrompt({ prediction, onChange }) {
  const today = toIsoDate(new Date());

  // undefined while loading; null when no cycle has been logged
  const [activeCycle, setActiveCycle] = useState(undefined);
  const [step, setStep] = useState("ask");
  const [endDate, setEndDate] = useState("");
  const [startDate, setStartDate] = useState(today);
  const [uncertain, setUncertain] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState(null);

  useEffect(() => {
    getCurrentCycle()
      .then(setActiveCycle)
      .catch((loadError) => setError(loadError.message));
  }, []);

  // Runs a save, shows any backend error, and returns whether it succeeded
  async function save(action) {
    setSaving(true);
    setError(null);

    try {
      await action();
      return true;
    } catch (saveError) {
      setError(saveError.message);
      return false;
    } finally {
      setSaving(false);
    }
  }

  async function handleStillLate() {
    if (await save(() => recordStillLate(activeCycle.id))) {
      onChange();
    }
  }

  function handleStarted() {
    setStep(activeCycle && !activeCycle.actualEndDate ? "end" : "start");
  }

  async function handleSaveEnd() {
    if (await save(() => recordPeriodEnd(activeCycle.id, endDate))) {
      setStep("start");
    }
  }

  async function handleSaveStart() {
    if (await save(() => recordPeriodStart(startDate, uncertain))) {
      onChange();
    }
  }

  const errorMessage = error && <p role="alert">{error}</p>;

  if (activeCycle === undefined && !error) {
    return null;
  }

  if (step === "end") {
    return (
      <div style={boxStyle}>
        <label>
          When did your previous period (started {formatDate(activeCycle.actualStartDate)}) end?{" "}
          <input
            type="date"
            value={endDate}
            min={activeCycle.actualStartDate}
            max={today}
            onChange={(event) => setEndDate(event.target.value)}
          />
        </label>
        <div>
          <button style={buttonStyle} disabled={!endDate || saving} onClick={handleSaveEnd}>
            Save end date
          </button>
          <button style={buttonStyle} disabled={saving} onClick={() => setStep("start")}>
            Skip, I don't remember
          </button>
        </div>
        {errorMessage}
      </div>
    );
  }

  if (step === "start") {
    return (
      <div style={boxStyle}>
        <label>
          When did your period start?{" "}
          <input
            type="date"
            value={startDate}
            min={activeCycle ? nextDay(activeCycle.actualStartDate) : undefined}
            max={today}
            onChange={(event) => setStartDate(event.target.value)}
          />
        </label>
        <div>
          <label>
            <input
              type="checkbox"
              checked={uncertain}
              onChange={(event) => setUncertain(event.target.checked)}
            />{" "}
            Not sure about this date
          </label>
        </div>
        <button style={buttonStyle} disabled={!startDate || saving} onClick={handleSaveStart}>
          Log period start
        </button>
        {errorMessage}
      </div>
    );
  }

  return (
    <div style={boxStyle}>
      <p style={{ marginTop: 0 }}>
        Your period was expected on {formatDate(prediction.expectedStartDate)} and
        is {prediction.daysLate} days late. Has it started?
      </p>
      <button style={buttonStyle} disabled={saving} onClick={handleStarted}>
        It started, I didn't log it
      </button>
      {activeCycle && (
        <button style={buttonStyle} disabled={saving} onClick={handleStillLate}>
          It's still late
        </button>
      )}
      {errorMessage}
    </div>
  );
}

export default GhostPrompt;
