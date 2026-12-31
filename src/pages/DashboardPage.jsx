import { useState, useEffect } from "react";
import PhaseTimeline from "../components/PhaseTimeline";
import GhostPrompt from "../components/GhostPrompt";
import NutritionPlate from "../components/nutrition/NutritionPlate";
import { Link } from "react-router-dom";
import { getPrediction } from "../services/predictionService";
import { getPatterns } from "../services/patternService";
import { toIsoDate } from "../utils/dateUtils";
import { describeCycle } from "../utils/displayPhase";
import DailyLog from "../components/DailyLog";
import EnergyCurve from "../components/EnergyCurve";
import FeelingSummary from "../components/FeelingSummary";
import { useDailyLogs } from "../hooks/useDailyLogs";

// Formats a backend "YYYY-MM-DD" date as MM/DD/YYYY
function formatDate(dateString) {
  const [year, month, day] = dateString.split("-");
  return `${month}/${day}/${year}`;
}

function pluralDays(count) {
  return `${count} ${count === 1 ? "day" : "days"}`;
}

// The one line about the expected period, from logged data only. Estimates
// appear only where they are labelled as estimates (the phase block and the
// calendar's projected days)
function ExpectedPeriod({ prediction }) {
  const { predictionState, expectedStartDate, daysLate, projectionsHidden } = prediction;

  if (predictionState === "NORMAL") {
    return <p>Next period expected: {formatDate(expectedStartDate)}</p>;
  }

  return (
    <>
      <p>
        Period expected {formatDate(expectedStartDate)} · {pluralDays(daysLate)} late
      </p>

      {projectionsHidden && <p>No estimate is shown while your period is late.</p>}
    </>
  );
}

function DashboardPage() {

  const [prediction, setPrediction] = useState(null);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(null);

  // Incremented to reload the prediction after a period is logged
  const [reloadCount, setReloadCount] = useState(0);

  const dailyLogs = useDailyLogs();
  const { changeCount } = dailyLogs;

  const [patterns, setPatterns] = useState(null);
  const [patternsLoading, setPatternsLoading] = useState(true);
  const [patternsError, setPatternsError] = useState(null);

  useEffect(() => {
    async function loadData() {
      try {
        setPrediction(await getPrediction());
      } catch (error) {
        setLoadError(error.message);
      } finally {
        setLoading(false);
      }
    }
    loadData();
  }, [reloadCount]);

  // Reloaded after a period, energy, or symptom change. Loaded separately, so
  // the rest of the page works without patterns
  useEffect(() => {
    let outdated = false;

    async function loadPatterns() {
      try {
        const loaded = await getPatterns();
        if (outdated) return;
        setPatterns(loaded);
        setPatternsError(null);
      } catch (error) {
        if (!outdated) setPatternsError(error.message);
      } finally {
        if (!outdated) setPatternsLoading(false);
      }
    }
    loadPatterns();

    // Ignore a slower, older response
    return () => {
      outdated = true;
    };
  }, [reloadCount, changeCount]);

  if (loading) {
    return <p style={{ padding: "2rem" }}>Loading cycle data...</p>;
  }

  if (loadError) {
    return (
      <div style={{ padding: "2rem" }}>
        <h1>CycleScope Dashboard</h1>
        <p role="alert">Could not load your cycle data: {loadError}</p>
      </div>
    );
  }

  const todayKey = toIsoDate(new Date());

  const cycle = describeCycle(prediction);

  return (
    <div style={{ 
      padding: "2rem" ,
      width: "100%",
      boxSizing: "border-box"
      }}> 

      <h1>CycleScope Dashboard</h1>

      <div
        style={{
          display: "flex",
          gap: "2rem",
          marginTop: "1.5rem",
          alignItems: "flex-start",
          width: "100%"
        }}
      >

        {/* Info Card */}

        <div
          style={{
            flex: "1 1 0",
            background: "#f9fafb",
            padding: "1.5rem",
            borderRadius: "12px"
          }}
        >

          <p>Cycle Start Date: {formatDate(prediction.cycleStartDate)}</p>
          <p>Predicted Cycle Length: {pluralDays(prediction.cycleLength)}</p>
          <ExpectedPeriod prediction={prediction} />

          {prediction.ghostPromptDue && (
            <GhostPrompt
              prediction={prediction}
              onChange={() => setReloadCount((count) => count + 1)}
            />
          )}

          <Link to={`/calendar?date=${todayKey}`}>
            <button
              style={{
                marginTop: "0.75rem",
                marginRight: "0.5rem",
                padding: "0.6rem 1rem",
                borderRadius: "10px",
                border: "none",
                background: "#fca5a5",
                fontWeight: "600",
                cursor: "pointer"
              }}
            >
              Log period
            </button>
          </Link>

          <Link to="/setup">
            <button
              style={{
                marginTop: "0.75rem",
                padding: "0.6rem 1rem",
                borderRadius: "10px",
                border: "none",
                background: "#d8b4fe",
                fontWeight: "600",
                cursor: "pointer"
              }}
            >
              Update Cycle Info
            </button>
          </Link>

          {cycle.showEstimate ? (
            <>
              <h2>Estimated Phase: {cycle.phase}</h2>
              <p>Estimated cycle day {cycle.cycleDay}</p>
              <p>
                Actual cycle day {prediction.cycleDay} · period{" "}
                {pluralDays(prediction.daysLate)} late
              </p>
            </>
          ) : (
            <>
              <h2>Cycle Day {cycle.cycleDay}</h2>
              <h2>Current Phase: {cycle.phase}</h2>
            </>
          )}

          {patternsError && <p role="alert">Could not load your pattern: {patternsError}</p>}

          {patternsLoading ? (
            <p>Loading your pattern...</p>
          ) : (
            <FeelingSummary patterns={patterns} phase={cycle.phase} cycleDay={cycle.cycleDay} />
          )}

          {patterns && <EnergyCurve patterns={patterns} cycleDay={cycle.cycleDay} />}

          <PhaseTimeline
            cycleDay={cycle.cycleDay}
            cycleLength={prediction.cycleLength}
            periodLength={cycle.periodLength}
            ovulationDay={prediction.ovulationDay}
            phase={cycle.phase}
            daysLate={cycle.showEstimate ? 0 : prediction.daysLate}
            estimate={cycle.showEstimate}
          />
        </div>
        
        {/* Right Side*/}

        <div
          style={{
            flex: "1 1 0",
            display: "flex",
            flexDirection: "column",
            gap: "1.5rem"
          }}
        >

          {/* Energy and symptoms card */}
          <div
            style={{
              background: "#f9fafb",
              padding: "1.5rem",
              borderRadius: "12px"
            }}
          >
            <h2 style={{ marginTop: 0 }}>How are you today?</h2>
            <DailyLog date={todayKey} logs={dailyLogs} />
          </div>

          {/* Nutrition Card*/}
          <div
            style={{
              background: "#f9fafb",
              padding: "1.5rem",
              borderRadius: "12px"
            }}
          >
              {cycle.showEstimate && (
                <p>Based on your estimated phase.</p>
              )}
              <NutritionPlate phase={cycle.phase} />
          </div>

        </div>

      </div>

    </div>

  );
}

export default DashboardPage;
