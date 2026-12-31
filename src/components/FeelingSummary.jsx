import { phaseInfo } from "../data/phaseInfo";

function formatDays({ fromDay, toDay }) {
  return `${fromDay}–${toDay}`;
}

// "lower on days 1–3 and 25–29", or null when there are no such stretches
function describeStretches(stretches, level, word) {
  const days = stretches.filter((stretch) => stretch.level === level).map(formatDays);
  return days.length > 0 ? `${word} on days ${days.join(" and ")}` : null;
}

// What to expect today: the person's own pattern when the backend found one,
// and general phase information while there is too little to go on
// (PROJECT_SPEC.md Section 7, "What is shown"). patterns is null if they could
// not be loaded.
function FeelingSummary({ patterns, phase, cycleDay }) {
  if (patterns?.energyStatus === "STEADY") {
    return (
      <>
        <h3 style={{ marginTop: "1rem" }}>Your pattern</h3>
        <p>Your energy looks fairly steady across your cycle.</p>
      </>
    );
  }

  if (patterns?.energyStatus === "PATTERN") {
    const { energyStretches, energyDays, symptomPatterns } = patterns;
    const includesToday = ({ fromDay, toDay }) => cycleDay >= fromDay && cycleDay <= toDay;

    const current = energyStretches.find(includesToday);
    const hasEstimate = energyDays.some((day) => day.cycleDay === cycleDay);
    const usualSymptoms = symptomPatterns.filter(includesToday).map(({ symptom }) => symptom);

    const overview = [
      describeStretches(energyStretches, "HIGH", "higher"),
      describeStretches(energyStretches, "LOW", "lower"),
    ].filter(Boolean).join(", and ");

    return (
      <>
        <h3 style={{ marginTop: "1rem" }}>Your pattern</h3>
        {current && (
          <p>
            <strong>
              Your energy is usually {current.level === "HIGH" ? "higher" : "lower"} around now.
            </strong>
          </p>
        )}
        {!current && hasEstimate && (
          <p>
            <strong>Your energy is usually close to your average around now.</strong>
          </p>
        )}
        {usualSymptoms.length > 0 && <p>You often log around now: {usualSymptoms.join(", ")}.</p>}
        <p>
          Your energy is usually {overview}. Based on{" "}
          {Math.max(...energyStretches.map((stretch) => stretch.cycles))} cycles.
        </p>
      </>
    );
  }

  const { symptoms, message } = phaseInfo[phase];

  return (
    <>
      <h3 style={{ marginTop: "1rem" }}>How you might feel today</h3>
      <p>Common in this phase:</p>
      <ul>
        {symptoms.map((symptom) => (
          <li key={symptom}>{symptom}</li>
        ))}
      </ul>
      <p>{message}</p>
      {patterns && <p>Keep logging your energy to see your own pattern here.</p>}
    </>
  );
}

export default FeelingSummary;
