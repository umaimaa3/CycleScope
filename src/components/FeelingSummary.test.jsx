import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import FeelingSummary from "./FeelingSummary";

const pattern = {
  energyStatus: "PATTERN",
  energyDays: Array.from({ length: 29 }, (_, i) => ({ cycleDay: i + 1, estimate: 3 })),
  energyStretches: [
    { fromDay: 1, toDay: 3, level: "LOW", cycles: 7 },
    { fromDay: 9, toDay: 17, level: "HIGH", cycles: 7 },
    { fromDay: 25, toDay: 29, level: "LOW", cycles: 6 },
  ],
  symptomPatterns: [
    { symptom: "Cramps", fromDay: 1, toDay: 3, cycles: 7 },
    { symptom: "Fatigue", fromDay: 1, toDay: 4, cycles: 7 },
  ],
};

const show = (patterns, cycleDay) =>
  render(<FeelingSummary patterns={patterns} phase="Luteal" cycleDay={cycleDay} />);

describe("FeelingSummary", () => {
  it("describes today and the whole pattern", () => {
    show(pattern, 2);

    expect(screen.getByText("Your energy is usually lower around now.")).toBeInTheDocument();
    expect(screen.getByText("You often log around now: Cramps, Fatigue.")).toBeInTheDocument();
    expect(screen.getByText(
      "Your energy is usually higher on days 9–17, and lower on days 1–3 and 25–29. Based on 7 cycles."
    )).toBeInTheDocument();
    expect(screen.queryByText("How you might feel today")).not.toBeInTheDocument();
  });

  it("says when today is close to average", () => {
    show(pattern, 20);

    expect(screen.getByText("Your energy is usually close to your average around now."))
      .toBeInTheDocument();
    expect(screen.queryByText(/You often log/)).not.toBeInTheDocument();
  });

  it("says nothing about today when the cycle is longer than the pattern", () => {
    show(pattern, 36);

    expect(screen.queryByText(/around now/)).not.toBeInTheDocument();
    expect(screen.getByText(/higher on days 9–17/)).toBeInTheDocument();
  });

  it("does not show general information when energy is steady", () => {
    show({ energyStatus: "STEADY" }, 5);

    expect(screen.getByText("Your energy looks fairly steady across your cycle.")).toBeInTheDocument();
    expect(screen.queryByText("Common in this phase:")).not.toBeInTheDocument();
  });

  it("shows general information and an invitation to log when there is too little data", () => {
    show({ energyStatus: "NOT_ENOUGH_DATA" }, 20);

    expect(screen.getByText("Common in this phase:")).toBeInTheDocument();
    expect(screen.getByText("Irritability")).toBeInTheDocument();
    expect(screen.getByText("Keep logging your energy to see your own pattern here."))
      .toBeInTheDocument();
  });
});
