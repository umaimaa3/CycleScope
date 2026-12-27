// Chooses which phase and cycle day a page shows, from backend prediction fields
// (PROJECT_SPEC.md Section 4, "Phase display while in GHOST"). Used by the
// Dashboard and the Nutrition page so they always agree.
//
// In GHOST the main phase is the projected phase, labelled as an estimate.
// While a "still late" answer hides projections (projectedPhase is null), and
// outside GHOST, the actual phase is shown.
export function describeCycle(prediction) {
  const showEstimate =
    prediction.predictionState === "GHOST" && prediction.projectedPhase != null;

  return {
    showEstimate,
    phase: showEstimate ? prediction.projectedPhase : prediction.phase,
    cycleDay: showEstimate ? prediction.projectedCycleDay : prediction.cycleDay,
    // Projected cycles use the predicted period length; the actual cycle
    // uses the logged one once a period end is logged
    periodLength: showEstimate ? prediction.periodLength : prediction.phasePeriodLength,
  };
}
