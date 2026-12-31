// Cycle-day numbers under a chart, centred on their days: day 1 and every fifth
function DayNumbers({ cycleLength }) {
  const days = Array.from({ length: cycleLength }, (_, i) => i + 1)
    .filter((day) => day === 1 || day % 5 === 0);

  return (
    <div data-testid="day-numbers" style={{ position: "relative", height: "1.2rem", marginTop: "6px" }}>
      {days.map((day) => (
        <span
          key={day}
          style={{
            position: "absolute",
            left: `${((day - 0.5) / cycleLength) * 100}%`,
            transform: "translateX(-50%)",
            fontSize: "12px",
            color: "#64748b",
          }}
        >
          {day}
        </span>
      ))}
    </div>
  );
}

export default DayNumbers;
