import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import PhaseTimeline from "./PhaseTimeline";

function segmentWidths() {
  return [...screen.getByTestId("phase-bar").children]
    .slice(0, 4)
    .map((segment) => segment.style.width);
}

describe("PhaseTimeline", () => {
  it("uses the backend's ovulation day for the phase segments", () => {
    // 28-day cycle, 5-day period, ovulation on day 15 (as PredictionEngine):
    // days 1-5 menstrual, 6-14 follicular, 15 ovulation, 16-28 luteal
    render(
      <PhaseTimeline cycleDay={10} cycleLength={28} periodLength={5}
        ovulationDay={15} phase="Follicular" />
    );

    const day = 100 / 28;
    expect(segmentWidths().map(parseFloat)).toEqual(
      [5 * day, 9 * day, 1 * day, 13 * day].map((width) => expect.closeTo(width, 5))
    );
    expect(screen.getByText("Day 10 of 28")).toBeInTheDocument();
  });

  it("keeps the marker inside the bar on a late cycle", () => {
    render(
      <PhaseTimeline cycleDay={40} cycleLength={28} periodLength={5}
        ovulationDay={15} phase="Luteal" daysLate={12} />
    );

    expect(screen.getByTestId("phase-marker").style.left).toBe("100%");
    expect(screen.getByText("Day 40 · period 12 days late")).toBeInTheDocument();
  });

  it("labels an estimate", () => {
    render(
      <PhaseTimeline cycleDay={2} cycleLength={28} periodLength={5}
        ovulationDay={15} phase="Menstrual" estimate />
    );

    expect(screen.getByText("Estimated Cycle Progress")).toBeInTheDocument();
  });

  it("has no ovulation segment when the period covers the ovulation day", () => {
    render(
      <PhaseTimeline cycleDay={3} cycleLength={20} periodLength={12}
        ovulationDay={11} phase="Menstrual" />
    );

    expect(segmentWidths()).toEqual(["60%", "0%", "0%", "40%"]);
  });
});
