import { useState } from "react";
import { ENERGY_LABELS } from "../data/energyLabels";
import DayNumbers from "./DayNumbers";

const LINE_COLOUR = "#7c3aed";

const axisLabelStyle = { fontSize: "12px", color: "#64748b" };

// Height of a 1-5 rating in the chart, in percent from the top
const top = (rating) => ((5 - rating) / 4) * 100;

// The person's usual energy on each cycle day, from the backend's patterns.
//
// Drawn on the same horizontal scale as PhaseTimeline, with the same position
// for today, so it can sit directly above it. Days without an estimate leave a
// gap in the line.
//
// detailed is the larger version on the Insights page: it adds each rating as a
// dot, and leaves the heading and explanation to the page.
function EnergyCurve({ patterns, cycleDay, detailed = false }) {
  const [hoveredDay, setHoveredDay] = useState(null);

  const { cycleLength, energyDays, energyEntries, energyStretches, averageEnergy } = patterns;

  if (energyDays.length === 0) {
    return null;
  }

  const left = (day) => ((day - 0.5) / cycleLength) * 100;
  const estimateOn = (day) => energyDays.find((entry) => entry.cycleDay === day)?.estimate;

  const path = energyDays
    .map(({ cycleDay: day, estimate }, index) => {
      const continues = index > 0 && energyDays[index - 1].cycleDay === day - 1;
      return `${continues ? "L" : "M"}${left(day)} ${top(estimate)}`;
    })
    .join(" ");

  const todayEstimate = estimateOn(cycleDay);
  const hoveredEstimate = estimateOn(hoveredDay);

  function handleMouseMove(event) {
    const box = event.currentTarget.getBoundingClientRect();
    const day = Math.floor(((event.clientX - box.left) / box.width) * cycleLength) + 1;
    setHoveredDay(Math.min(Math.max(day, 1), cycleLength));
  }

  const dot = (day, estimate) => (
    <div
      style={{
        position: "absolute",
        left: `${left(day)}%`,
        top: `${top(estimate)}%`,
        width: "8px",
        height: "8px",
        borderRadius: "50%",
        border: "2px solid #f9fafb",
        background: LINE_COLOUR,
        transform: "translate(-50%, -50%)",
      }}
    />
  );

  return (
    <div style={{ marginTop: detailed ? 0 : "2rem" }}>
      {!detailed && <h3>Your Usual Energy</h3>}

      <div style={{ ...axisLabelStyle, marginTop: "0.75rem" }}>
        Energy (1 = very low, 5 = very high)
      </div>

      <div
        role="img"
        aria-label={`Usual energy from day 1 to day ${cycleLength} of your cycle, rated from 1 to 5`}
        onMouseMove={handleMouseMove}
        onMouseLeave={() => setHoveredDay(null)}
        style={{ position: "relative", height: detailed ? "240px" : "120px", marginTop: "0.6rem" }}
      >
        {/* Rating numbers, outside the plot so it stays aligned with the phase bar */}
        {[1, 3, 5].map((rating) => (
          <div key={rating}>
            <span
              style={{
                position: "absolute",
                left: "-14px",
                top: `${top(rating)}%`,
                transform: "translateY(-50%)",
                fontSize: "11px",
                color: "#64748b",
              }}
            >
              {rating}
            </span>
            <div
              style={{
                position: "absolute",
                left: 0,
                right: 0,
                top: `${top(rating)}%`,
                borderTop: "1px solid #e2e8f0",
              }}
            />
          </div>
        ))}

        {/* Stretches of higher or lower energy, labelled away from the line */}
        {energyStretches.map(({ fromDay, toDay, level }) => (
          <div
            key={fromDay}
            data-testid="energy-stretch"
            style={{
              position: "absolute",
              left: `${((fromDay - 1) / cycleLength) * 100}%`,
              width: `${((toDay - fromDay + 1) / cycleLength) * 100}%`,
              top: 0,
              bottom: 0,
              display: "flex",
              justifyContent: "center",
              alignItems: level === "HIGH" ? "flex-end" : "flex-start",
              background: "rgba(124, 58, 237, 0.08)",
              fontSize: "11px",
              lineHeight: 1.6,
              color: "#475569",
            }}
          >
            {level === "HIGH" ? "Higher" : "Lower"}
          </div>
        ))}

        <div
          style={{
            position: "absolute",
            left: 0,
            right: 0,
            top: `${top(averageEnergy)}%`,
            borderTop: "1px dashed #94a3b8",
          }}
        />

        {/* Equal ratings on the same day overlap and look darker */}
        {detailed && energyEntries.map(({ cycleDay: day, rating }, index) => (
          <div
            key={index}
            data-testid="energy-entry"
            style={{
              position: "absolute",
              left: `${left(day)}%`,
              top: `${top(rating)}%`,
              width: "10px",
              height: "10px",
              borderRadius: "50%",
              background: LINE_COLOUR,
              opacity: 0.2,
              transform: "translate(-50%, -50%)",
            }}
          />
        ))}

        <svg
          viewBox="0 0 100 100"
          preserveAspectRatio="none"
          style={{ position: "absolute", width: "100%", height: "100%", overflow: "visible" }}
        >
          <path
            d={path}
            fill="none"
            stroke={LINE_COLOUR}
            strokeWidth="2"
            strokeLinejoin="round"
            strokeLinecap="round"
            vectorEffect="non-scaling-stroke"
          />
        </svg>

        {/* Today, at the same position as the phase bar's marker */}
        <div
          data-testid="energy-today"
          style={{
            position: "absolute",
            left: `${Math.min(left(cycleDay), 100)}%`,
            top: 0,
            bottom: 0,
            width: "2px",
            background: "black",
            transform: "translateX(-50%)",
          }}
        />
        {todayEstimate != null && dot(cycleDay, todayEstimate)}

        {hoveredEstimate != null && (
          <>
            {dot(hoveredDay, hoveredEstimate)}
            <div
              role="tooltip"
              style={{
                position: "absolute",
                left: `${Math.min(Math.max(left(hoveredDay), 15), 85)}%`,
                bottom: "calc(100% + 4px)",
                transform: "translateX(-50%)",
                padding: "4px 8px",
                background: "white",
                border: "1px solid #cbd5e1",
                borderRadius: "6px",
                fontSize: "12px",
                whiteSpace: "nowrap",
                pointerEvents: "none",
              }}
            >
              Day {hoveredDay}: <strong>{hoveredEstimate.toFixed(1)}</strong>{" "}
              {ENERGY_LABELS[Math.round(hoveredEstimate) - 1]}
            </div>
          </>
        )}
      </div>

      <DayNumbers cycleLength={cycleLength} />
      <div style={{ ...axisLabelStyle, textAlign: "center" }}>Cycle day</div>

      {!detailed && (
        <p style={{ ...axisLabelStyle, margin: "0.5rem 0 0" }}>The dashed line is your average.</p>
      )}
    </div>
  );
}

export default EnergyCurve;
