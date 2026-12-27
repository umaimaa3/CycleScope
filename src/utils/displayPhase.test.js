import { describe, expect, it } from "vitest";
import { describeCycle } from "./displayPhase";

const base = {
  phase: "Luteal",
  cycleDay: 147,
  periodLength: 5,
  phasePeriodLength: 3,
  projectedPhase: null,
  projectedCycleDay: null,
};

describe("describeCycle", () => {
  it("shows the actual phase outside GHOST", () => {
    expect(describeCycle({ ...base, predictionState: "EXTENDED" })).toEqual({
      showEstimate: false, phase: "Luteal", cycleDay: 147, periodLength: 3,
    });
  });

  it("shows the projected phase as an estimate in GHOST", () => {
    expect(describeCycle({
      ...base, predictionState: "GHOST", projectedPhase: "Menstrual", projectedCycleDay: 2,
    })).toEqual({ showEstimate: true, phase: "Menstrual", cycleDay: 2, periodLength: 5 });
  });

  it("shows the actual phase in GHOST while projections are hidden", () => {
    expect(describeCycle({ ...base, predictionState: "GHOST" }).phase).toBe("Luteal");
  });
});
