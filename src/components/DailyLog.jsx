import { useState } from "react";

const ENERGY_LABELS = ["Very low", "Low", "Medium", "High", "Very high"];
const LEVELS = [1, 2, 3, 4, 5];

const headingStyle = { margin: "1rem 0 0.5rem", fontSize: "1rem" };

function buttonColours(selected) {
  return {
    border: "none",
    cursor: "pointer",
    color: "inherit",
    background: selected ? "#d8b4fe" : "#e2e8f0",
    fontWeight: selected ? "600" : "400",
  };
}

// One group of symptoms. Choosing a symptom asks for its strength; choosing a
// logged symptom removes it
function SymptomGroup({ title, options, logs, pending, busy, onChoose, onRemove, onSave }) {
  const pendingHere = options.some((option) => option.label === pending);

  return (
    <div role="group" aria-label={title}>
      <h3 style={headingStyle}>{title}</h3>

      <div style={{ display: "flex", flexWrap: "wrap", gap: "8px" }}>
        {options.map(({ label }) => {
          const log = logs.find((entry) => entry.symptom === label);

          return (
            <button
              key={label}
              aria-pressed={Boolean(log)}
              aria-label={log ? `Remove ${label}` : label}
              disabled={busy}
              onClick={() => (log ? onRemove(log.id) : onChoose(label))}
              style={{
                ...buttonColours(log || pending === label),
                borderRadius: "999px",
                padding: "7px 12px",
              }}
            >
              {label}
              {log && `${log.intensity ? ` • ${log.intensity}` : ""} ×`}
            </button>
          );
        })}
      </div>

      {pendingHere && (
        <div
          role="group"
          aria-label={`${pending} strength`}
          style={{
            display: "flex",
            flexWrap: "wrap",
            alignItems: "center",
            gap: "6px 14px",
            marginTop: "10px",
            padding: "10px 8px",
            background: "white",
            border: "1px solid #ddd6fe",
            borderRadius: "10px",
          }}
        >
          <strong>{pending}</strong>
          <span style={{ display: "flex", alignItems: "center", gap: "4px", whiteSpace: "nowrap", fontSize: "0.8rem" }}>
            A little
            {LEVELS.map((level) => (
              <button
                key={level}
                disabled={busy}
                onClick={() => onSave(level)}
                style={{
                  ...buttonColours(false),
                  width: "24px",
                  height: "24px",
                  padding: 0,
                  borderRadius: "50%",
                }}
              >
                {level}
              </button>
            ))}
            A lot
          </span>
        </div>
      )}
    </div>
  );
}

// Logs energy and symptoms for one date, using the logs from useDailyLogs.
// With collapseSymptoms, the symptoms stay behind a button until asked for.
function DailyLog({ date, logs, collapseSymptoms = false }) {
  const [showSymptoms, setShowSymptoms] = useState(!collapseSymptoms);
  const [pending, setPending] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);

  if (logs.loading) {
    return <p>Loading your log...</p>;
  }

  if (logs.loadError) {
    return <p role="alert">Could not load your log: {logs.loadError}</p>;
  }

  const rating = logs.energyLogs.find((log) => log.logDate === date)?.rating;
  const symptoms = logs.symptomLogs.filter((log) => log.logDate === date);

  // Runs a change, shows any backend error, and returns whether it succeeded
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

  async function handleSaveSymptom(level) {
    if (await run(() => logs.addSymptom(date, pending, level))) {
      setPending(null);
    }
  }

  const groupProps = {
    logs: symptoms,
    pending,
    busy,
    onChoose: (label) => setPending(pending === label ? null : label),
    onRemove: (id) => run(() => logs.removeSymptom(id)),
    onSave: handleSaveSymptom,
  };

  return (
    <div>
      {error && <p role="alert">{error}</p>}

      <div role="group" aria-label="Energy">
        <h3 style={{ ...headingStyle, marginTop: 0 }}>Energy</h3>

        <div style={{ display: "grid", gridTemplateColumns: "repeat(5, minmax(0, 1fr))", gap: "4px" }}>
          {ENERGY_LABELS.map((label, index) => {
            const level = index + 1;
            const selected = rating === level;

            return (
              <button
                key={level}
                aria-pressed={selected}
                aria-label={`${level} ${label}`}
                disabled={busy}
                onClick={() =>
                  run(() => (selected ? logs.removeEnergy(date) : logs.saveEnergy(date, level)))
                }
                style={{
                  ...buttonColours(selected),
                  borderRadius: "10px",
                  padding: "8px 0",
                  fontSize: "0.7rem",
                }}
              >
                <strong style={{ display: "block", fontSize: "1.05rem" }}>{level}</strong>
                {label}
              </button>
            );
          })}
        </div>
      </div>

      {showSymptoms ? (
        <>
          <SymptomGroup
            title="Feeling good"
            options={logs.options.filter((option) => option.positive)}
            {...groupProps}
          />
          <SymptomGroup
            title="Not so good"
            options={logs.options.filter((option) => !option.positive)}
            {...groupProps}
          />
        </>
      ) : (
        <button
          onClick={() => setShowSymptoms(true)}
          style={{
            ...buttonColours(false),
            marginTop: "0.75rem",
            borderRadius: "6px",
            padding: "6px 12px",
          }}
        >
          {symptoms.length > 0 ? `Symptoms (${symptoms.length} logged)` : "Log symptoms"}
        </button>
      )}
    </div>
  );
}

export default DailyLog;
