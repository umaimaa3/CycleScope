import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import EnergyCurve from "./EnergyCurve";

const patterns = {
  cycleLength: 10,
  averageEnergy: 3,
  energyDays: [
    { cycleDay: 1, estimate: 1 },
    { cycleDay: 2, estimate: 2 },
    { cycleDay: 5, estimate: 5 },
    { cycleDay: 6, estimate: 4.2 },
  ],
  energyStretches: [{ fromDay: 1, toDay: 2, level: "LOW", cycles: 3 }],
};

describe("EnergyCurve", () => {
  it("draws the estimates and leaves a gap for days without one", () => {
    const { container } = render(<EnergyCurve patterns={patterns} cycleDay={2} />);

    expect(container.querySelector("path").getAttribute("d"))
      .toMatch(/^M5 100 L15 75 M45 0 L55/);
  });

  it("labels both axes", () => {
    render(<EnergyCurve patterns={patterns} cycleDay={2} />);

    expect(screen.getByText("Energy (1 = very low, 5 = very high)")).toBeInTheDocument();
    expect(screen.getByText("Cycle day")).toBeInTheDocument();
    expect(screen.getByTestId("day-numbers")).toHaveTextContent("1510");
  });

  it("marks the stretches and today", () => {
    render(<EnergyCurve patterns={patterns} cycleDay={2} />);

    const stretch = screen.getByTestId("energy-stretch");
    expect(stretch).toHaveTextContent("Lower");
    expect(stretch.style.left).toBe("0%");
    expect(stretch.style.width).toBe("20%");
    expect(screen.getByTestId("energy-today").style.left).toBe("15%");
  });

  it("keeps today's marker inside the chart on a late cycle", () => {
    render(<EnergyCurve patterns={patterns} cycleDay={14} />);

    expect(screen.getByTestId("energy-today").style.left).toBe("100%");
  });

  it("shows a day's value on hover, and nothing for a day without one", () => {
    render(<EnergyCurve patterns={patterns} cycleDay={2} />);
    const chart = screen.getByRole("img");
    chart.getBoundingClientRect = () => ({ left: 0, width: 100 });

    fireEvent.mouseMove(chart, { clientX: 55 });
    expect(screen.getByRole("tooltip")).toHaveTextContent("Day 6: 4.2 High");

    fireEvent.mouseMove(chart, { clientX: 35 });
    expect(screen.queryByRole("tooltip")).not.toBeInTheDocument();
  });

  it("adds each rating when detailed", () => {
    const energyEntries = [{ cycleDay: 1, rating: 1 }, { cycleDay: 1, rating: 2 }];

    render(<EnergyCurve patterns={{ ...patterns, energyEntries }} cycleDay={2} detailed />);

    const entries = screen.getAllByTestId("energy-entry");
    expect(entries.map((entry) => entry.style.top)).toEqual(["100%", "75%"]);
  });

  it("shows nothing without any estimates", () => {
    const { container } = render(
      <EnergyCurve patterns={{ ...patterns, energyDays: [], averageEnergy: null }} cycleDay={2} />
    );

    expect(container).toBeEmptyDOMElement();
  });
});
