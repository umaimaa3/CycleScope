// Shows where a cycle day falls among the phases of one cycle.
//
// All values come from the backend prediction, so this component does not
// calculate phases itself. ovulationDay and cycleDay are 1-based.
// daysLate > 0 keeps the marker at the end of the bar instead of past it.
// estimate labels the bar as a projection (used in GHOST).
function PhaseTimeline({
  cycleDay,
  cycleLength,
  periodLength,
  ovulationDay,
  phase,
  daysLate = 0,
  estimate = false,
}) {
  const percent = (days) => (Math.max(days, 0) / cycleLength) * 100;

  // Day ranges match PredictionEngine.calculatePhase: the period comes first,
  // then the follicular days before the ovulation day, then the luteal days
  const menstrualDays = Math.min(periodLength, cycleLength);
  const follicularDays = ovulationDay - 1 - menstrualDays;
  const ovulationDays = ovulationDay > menstrualDays ? 1 : 0;
  const lutealDays = cycleLength - Math.max(ovulationDay, menstrualDays);

  // Centre the marker on the day, and keep it within the bar
  const markerPercent = Math.min(((cycleDay - 0.5) / cycleLength) * 100, 100);

  const late = daysLate > 0;

  return (
    <div style={{ marginTop: "2rem" }}>
      <h3>{estimate ? "Estimated Cycle Progress" : "Cycle Progress"}</h3>
      <br />

      <div
        data-testid="phase-bar"
        style={{
          position: "relative",
          display: "flex",
          height: "20px",
          borderRadius: "10px",
          overflow: "visible",
          opacity: estimate ? 0.6 : 1,
        }}
      >
        <div style={{ width: `${percent(menstrualDays)}%`, background: "#fca5a5" }} />
        <div style={{ width: `${percent(follicularDays)}%`, background: "#86efac" }} />
        <div style={{ width: `${percent(ovulationDays)}%`, background: "#fde047" }} />
        <div style={{ width: `${percent(lutealDays)}%`, background: "#c4b5fd" }} />

        <div
          style={{
            position: "absolute",
            left: `${markerPercent}%`,
            top: "-25px",
            transform: "translateX(-50%)",
            fontSize: "12px",
            fontWeight: "bold",
            whiteSpace: "nowrap",
          }}
        >
          {phase}
        </div>

        {/* Marker */}
        <div
          data-testid="phase-marker"
          style={{
            position: "absolute",
            left: `${markerPercent}%`,
            top: "-5px",
            width: "10px",
            height: "30px",
            background: "black",
            transform: "translateX(-50%)",
          }}
        />
      </div>

      <p>
        {late
          ? `Day ${cycleDay} · period ${daysLate} ${daysLate === 1 ? "day" : "days"} late`
          : `Day ${cycleDay} of ${cycleLength}`}
      </p>
    </div>
  );
}

export default PhaseTimeline;
