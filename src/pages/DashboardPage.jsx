import { useState, useEffect } from "react";
import PhaseTimeline from "../components/PhaseTimeline";
import NutritionPlate from "../components/nutrition/NutritionPlate";
import { phaseInfo } from "../data/phaseInfo";
import { Link } from "react-router-dom";
import { getPrediction } from "../services/predictionService";
import { toIsoDate } from "../utils/dateUtils";
import {
  getSymptomLogs,
  addSymptomLog,
  deleteSymptomLog
} from "../services/symptomLogService";

// Formats a backend "YYYY-MM-DD" date as MM/DD/YYYY
function formatDate(dateString) {
  const [year, month, day] = dateString.split("-");
  return `${month}/${day}/${year}`;
}

function pluralDays(count) {
  return `${count} ${count === 1 ? "day" : "days"}`;
}

// What the Dashboard shows for the current cycle, chosen from backend fields
// (PROJECT_SPEC.md Section 4, "Phase display while in GHOST"). In GHOST the
// main phase is the projected phase, labelled as an estimate; while a
// "still late" answer hides projections, the actual phase is shown.
function describeCycle(prediction, todayKey) {
  const showEstimate =
    prediction.predictionState === "GHOST" && prediction.projectedPhase != null;

  // The first projected period starting today or later. In EXTENDED the
  // backend projects the next period to start today
  const nextEstimate = prediction.projections.find(
    (projection) => projection.startDate >= todayKey
  );

  return {
    showEstimate,
    phase: showEstimate ? prediction.projectedPhase : prediction.phase,
    cycleDay: showEstimate ? prediction.projectedCycleDay : prediction.cycleDay,
    periodLength: showEstimate ? prediction.periodLength : prediction.phasePeriodLength,
    nextEstimate,
  };
}

// Text about the expected period for each prediction state
function ExpectedPeriod({ prediction, nextEstimate }) {
  const { predictionState, expectedStartDate, daysLate, projectionsHidden } = prediction;

  if (predictionState === "NORMAL") {
    return <p>Next Predicted Period: {formatDate(expectedStartDate)}</p>;
  }

  return (
    <>
      <p>
        Period expected {formatDate(expectedStartDate)} · {pluralDays(daysLate)} late
      </p>

      {projectionsHidden ? (
        <p>No estimate is shown while your period is late.</p>
      ) : (
        nextEstimate && (
          <p>
            {predictionState === "GHOST" ? "Estimated next period" : "Next period predicted"}:{" "}
            {formatDate(nextEstimate.startDate)}
          </p>
        )
      )}
    </>
  );
}

function DashboardPage() {

  const [prediction, setPrediction] = useState(null);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(null);

  const [symptomLogs, setSymptomLogs] = useState([]);
  const [pendingSymptom, setPendingSymptom] = useState(null);
  const [editingLog, setEditingLog] = useState(null);

  const symptomOptions = [
    "Cramps",
    "Headache",
    "Fatigue",
    "Bloating",
    "Mood changes",
    "Back pain",
    "Acne",
    "Cravings",
    "Nausea"
  ];

  // Errors from symptom changes, shown in the symptom card
  const [symptomError, setSymptomError] = useState(null);

  useEffect(() => {
    async function loadData() {
      try {
        const [loadedPrediction, symptoms] = await Promise.all([
          getPrediction(),
          getSymptomLogs(),
        ]);

        setPrediction(loadedPrediction);
        setSymptomLogs(symptoms);
      } catch (error) {
        setLoadError(error.message);
      } finally {
        setLoading(false);
      }
    }
    loadData();
  }, []);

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

  const cycle = describeCycle(prediction, todayKey);

  const currentPhaseInfo = phaseInfo[cycle.phase];

  const todaysSymptoms = symptomLogs.filter(
    (log) => log.logDate === todayKey
  );

  // Adds a symptom, or replaces an existing log when editing
  async function handleSaveSymptom(level) {
    setSymptomError(null);

    try {
      if (editingLog) {
        await deleteSymptomLog(editingLog.id);
      }

      const saved = await addSymptomLog(todayKey, pendingSymptom, level);

      setSymptomLogs((prev) => [
        ...prev.filter((log) => !editingLog || log.id !== editingLog.id),
        saved
      ]);
    } catch (error) {
      setSymptomError(error.message);
    }

    setPendingSymptom(null);
    setEditingLog(null);
  }

  async function handleDeleteSymptom(id) {
    setSymptomError(null);

    try {
      await deleteSymptomLog(id);
      setSymptomLogs(symptomLogs.filter((log) => log.id !== id));
    } catch (error) {
      setSymptomError(error.message);
    }
  }

  return (
    <div style={{ 
      padding: "2rem" ,
      width: "100%"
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
          <ExpectedPeriod prediction={prediction} nextEstimate={cycle.nextEstimate} />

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

          <h3 style={{ marginTop: "1rem" }}>How you might feel today</h3>
          <ul>
            {currentPhaseInfo.symptoms.map((symptom, index) => (
              <li key={index}>{symptom}</li>
            ))}
          </ul>
          <p>{currentPhaseInfo.message}</p>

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

          {/* Symptoms Card*/}
          <div
            style={{
              background: "#f9fafb",
              padding: "1.5rem",
              borderRadius: "12px"
            }}
          >

            <h2>Today's Symptom Log</h2>

            {symptomError && <p role="alert">{symptomError}</p>}

            {pendingSymptom && (
              <div style={{ marginBottom: "1rem" }}>
                <p style={{ fontWeight: "600", marginBottom: "0.5rem" }}>
                  How would you rate this today?
                </p>

                <div style={{ display: "flex", gap: "8px" }}>
                  {[1, 2, 3, 4, 5].map((level) => (
                    <button
                      key={level}
                      onClick={() => handleSaveSymptom(level)}
                      style={{
                        border: "none",
                        borderRadius: "999px",
                        padding: "6px 10px",
                        cursor: "pointer",
                        background: "#e2e8f0"
                      }}
                    >
                      {level}
                    </button>
                  ))}
                </div>
              </div>
            )}

            <div style={{ display: "flex", flexWrap: "wrap", gap: "8px", marginTop: "1rem" }}>

              {symptomOptions.map((symptom) => {
                const existingLog = todaysSymptoms?.find(
                  (log) => log.symptom === symptom
                );

                const isSelected = Boolean(existingLog);

                return (
                  <button
                    key={symptom}
                      onClick={() => {
                        setPendingSymptom(symptom);
                        setEditingLog(existingLog || null);
                      }}
                      style={{
                        border: "none",
                        borderRadius: "999px",
                        padding: "8px 12px",
                        cursor: "pointer",
                        background: isSelected ? "#d8b4fe" : "#e2e8f0",
                        fontWeight: isSelected ? "600" : "400",
                        display: "flex",
                        alignItems: "center",
                        gap: "6px"
                      }}
                    >
                      {/* symptom label + intensity */}
                      <span>
                        {isSelected && existingLog?.intensity
                          ? `${symptom} • ${existingLog.intensity}`
                          : symptom}
                      </span>

                      {/* DELETE BUTTON */}
                      {isSelected && (
                        <span
                          onClick={(e) => {
                            e.stopPropagation(); // prevents opening edit modal
                            handleDeleteSymptom(existingLog.id);
                          }}
                          style={{
                            marginLeft: "4px",
                            fontSize: "14px",
                            cursor: "pointer",
                            opacity: 0.7
                          }}
                        >
                          ✕
                        </span>
                      )}
                    
                  </button>
                );
              })}
            </div>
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
