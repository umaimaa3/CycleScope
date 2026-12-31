import { Fragment, useEffect, useState } from "react";
import DayNumbers from "../components/DayNumbers";
import EnergyCurve from "../components/EnergyCurve";
import { getPatterns } from "../services/patternService";
import { getPrediction } from "../services/predictionService";
import { getSymptomOptions } from "../services/symptomLogService";
import { describeCycle } from "../utils/displayPhase";

const cardStyle = {
  background: "#f9fafb",
  padding: "1.5rem",
  borderRadius: "12px",
  marginTop: "1.5rem",
};

// Labels on the left and charts on the right, so the energy chart and the
// symptom rows share the same cycle-day scale
const rowStyle = {
  display: "grid",
  gridTemplateColumns: "170px minmax(0, 1fr)",
  columnGap: "2rem",
  alignItems: "center",
};

const noteStyle = { fontSize: "0.85rem", color: "#64748b" };

const formatDays = ({ fromDay, toDay }) => `days ${fromDay}–${toDay}`;

function LegendItem({ mark, children }) {
  return (
    <div style={{ display: "flex", alignItems: "center", gap: "8px", marginBottom: "0.5rem" }}>
      <span style={{ display: "flex", justifyContent: "center", width: "20px" }}>
        <span style={mark} />
      </span>
      {children}
    </div>
  );
}

function EnergySection({ patterns, cycleDay }) {
  const { energyStatus, energyStretches, energyDays } = patterns;

  return (
    <div style={cardStyle}>
      <h2 style={{ marginTop: 0 }}>Energy</h2>

      {energyStatus === "PATTERN" && (
        <ul>
          {energyStretches.map((stretch) => (
            <li key={stretch.fromDay}>
              Usually <strong>{stretch.level === "HIGH" ? "higher" : "lower"}</strong> on{" "}
              {formatDays(stretch)} (from {stretch.cycles} cycles)
            </li>
          ))}
        </ul>
      )}
      {energyStatus === "STEADY" && <p>Your energy looks fairly steady across your cycle.</p>}
      {energyStatus === "NOT_ENOUGH_DATA" && (
        <p>No clear pattern yet. Keep logging your energy to see your own pattern here.</p>
      )}

      {energyDays.length > 0 && (
        <>
          <div style={rowStyle}>
            <div style={noteStyle}>
              <LegendItem mark={{ width: "20px", height: "2px", background: "#7c3aed" }}>
                Usual energy
              </LegendItem>
              <LegendItem
                mark={{ width: "10px", height: "10px", borderRadius: "50%", background: "#7c3aed", opacity: 0.35 }}
              >
                Your ratings
              </LegendItem>
              <LegendItem mark={{ width: "20px", borderTop: "1px dashed #64748b" }}>
                Your average
              </LegendItem>
              <LegendItem mark={{ width: "2px", height: "16px", background: "black" }}>
                Today
              </LegendItem>
            </div>
            <EnergyCurve patterns={patterns} cycleDay={cycleDay} detailed />
          </div>

          <details style={{ marginTop: "1rem" }}>
            <summary>Show as a table</summary>
            <table style={{ marginTop: "0.5rem", textAlign: "left" }}>
              <thead>
                <tr>
                  <th style={{ paddingRight: "2rem" }}>Cycle day</th>
                  <th>Usual energy (1–5)</th>
                </tr>
              </thead>
              <tbody>
                {energyDays.map((day) => (
                  <tr key={day.cycleDay}>
                    <td>{day.cycleDay}</td>
                    <td>{day.estimate.toFixed(1)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </details>
        </>
      )}
    </div>
  );
}

function SymptomSection({ patterns, options }) {
  const { symptomPatterns, cycleLength } = patterns;

  const groups = [
    { title: "Feeling good", positive: true },
    { title: "Not so good", positive: false },
  ].map(({ title, positive }) => ({
    title,
    // A symptom can have more than one set of usual days
    symptoms: options
      .filter((option) => option.positive === positive)
      .map(({ label }) => ({
        label,
        found: symptomPatterns.filter((pattern) => pattern.symptom === label),
      }))
      .filter(({ found }) => found.length > 0),
  })).filter(({ symptoms }) => symptoms.length > 0);

  return (
    <div style={cardStyle}>
      <h2 style={{ marginTop: 0 }}>Usual days for each symptom</h2>

      {groups.length === 0 ? (
        <p>No usual days found yet. Keep logging how you feel to see them here.</p>
      ) : (
        <>
          {groups.map(({ title, symptoms }) => (
            <Fragment key={title}>
              <h3 style={{ marginBottom: "0.5rem" }}>{title}</h3>

              {symptoms.map(({ label, found }) => (
                <div key={label} style={{ ...rowStyle, marginBottom: "0.75rem" }}>
                  <div>
                    <strong>{label}</strong>
                    {found.map((pattern) => (
                      <div key={pattern.fromDay} style={noteStyle}>
                        {formatDays(pattern)}, in {pattern.cycles} cycles
                      </div>
                    ))}
                  </div>

                  <div style={{ position: "relative", height: "16px", background: "#eef2f6", borderRadius: "4px" }}>
                    {found.map(({ fromDay, toDay }) => (
                      <div
                        key={fromDay}
                        data-testid={`usual-days-${label}`}
                        style={{
                          position: "absolute",
                          left: `${((fromDay - 1) / cycleLength) * 100}%`,
                          width: `${((toDay - fromDay + 1) / cycleLength) * 100}%`,
                          height: "100%",
                          background: "#7c3aed",
                          borderRadius: "4px",
                        }}
                      />
                    ))}
                  </div>
                </div>
              ))}
            </Fragment>
          ))}

          <div style={rowStyle}>
            <span style={noteStyle}>Cycle day</span>
            <DayNumbers cycleLength={cycleLength} />
          </div>
        </>
      )}
    </div>
  );
}

// The patterns behind the Dashboard's energy curve in more detail, and the
// usual days of each symptom (PROJECT_SPEC.md Section 7)
function InsightsPage() {
  const [data, setData] = useState(null);
  const [loadError, setLoadError] = useState(null);

  useEffect(() => {
    async function loadData() {
      try {
        const [patterns, prediction, options] = await Promise.all([
          getPatterns(),
          getPrediction(),
          getSymptomOptions(),
        ]);
        setData({ patterns, prediction, options });
      } catch (error) {
        setLoadError(error.message);
      }
    }
    loadData();
  }, []);

  if (!data && !loadError) {
    return <p style={{ padding: "2rem" }}>Loading insights...</p>;
  }

  if (loadError) {
    return (
      <div style={{ padding: "2rem" }}>
        <h1>Insights</h1>
        <p role="alert">Could not load your insights: {loadError}</p>
      </div>
    );
  }

  const { patterns, prediction, options } = data;
  const { completedCycles } = patterns;

  return (
    <div style={{ padding: "2rem" }}>
      <h1>Insights</h1>
      <p>
        What your own logs show, from your current cycle
        {completedCycles > 0 &&
          ` and your last ${completedCycles === 1 ? "completed cycle" : `${completedCycles} completed cycles`}`}
        . These are patterns in what you logged, not proof of what causes them.
      </p>

      <EnergySection patterns={patterns} cycleDay={describeCycle(prediction).cycleDay} />
      <SymptomSection patterns={patterns} options={options} />
    </div>
  );
}

export default InsightsPage;
