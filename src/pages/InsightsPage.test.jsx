import { render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import InsightsPage from "./InsightsPage";
import { getPatterns } from "../services/patternService";
import { ApiError } from "../services/apiClient";

vi.mock("../services/patternService", () => ({ getPatterns: vi.fn() }));
vi.mock("../services/predictionService", () => ({
  getPrediction: vi.fn(() => Promise.resolve({ predictionState: "NORMAL", cycleDay: 3 })),
}));
vi.mock("../services/symptomLogService", () => ({
  getSymptomOptions: vi.fn(() => Promise.resolve([
    { label: "Cramps", positive: false },
    { label: "Nausea", positive: false },
    { label: "Focused", positive: true },
  ])),
}));

const empty = {
  cycleLength: 10,
  completedCycles: 0,
  energyStatus: "NOT_ENOUGH_DATA",
  averageEnergy: null,
  energyDays: [],
  energyEntries: [],
  energyStretches: [],
  symptomPatterns: [],
};

const found = {
  ...empty,
  completedCycles: 6,
  energyStatus: "PATTERN",
  averageEnergy: 3,
  energyDays: [{ cycleDay: 1, estimate: 1.5 }, { cycleDay: 2, estimate: 1.8 }],
  energyEntries: [{ cycleDay: 1, rating: 1 }, { cycleDay: 2, rating: 2 }],
  energyStretches: [{ fromDay: 1, toDay: 2, level: "LOW", cycles: 7 }],
  symptomPatterns: [
    { symptom: "Cramps", fromDay: 1, toDay: 2, cycles: 5 },
    { symptom: "Cramps", fromDay: 9, toDay: 10, cycles: 4 },
    { symptom: "Focused", fromDay: 6, toDay: 7, cycles: 3 },
  ],
};

beforeEach(() => {
  getPatterns.mockResolvedValue(found);
});

afterEach(() => {
  vi.clearAllMocks();
});

describe("InsightsPage", () => {
  it("shows the energy stretches, ratings, and number of cycles", async () => {
    render(<InsightsPage />);

    expect(await screen.findByText(/your last 6 completed cycles/)).toBeInTheDocument();
    expect(screen.getByRole("listitem"))
      .toHaveTextContent("Usually lower on days 1–2 (from 7 cycles)");
    expect(screen.getAllByTestId("energy-entry")).toHaveLength(2);
    expect(screen.getByTestId("energy-today").style.left).toBe("25%");
  });

  it("shows every set of usual days, and only symptoms that have some", async () => {
    render(<InsightsPage />);

    expect(await screen.findByText("days 1–2, in 5 cycles")).toBeInTheDocument();
    expect(screen.getByText("days 9–10, in 4 cycles")).toBeInTheDocument();
    expect(screen.getAllByTestId("usual-days-Cramps").map((bar) => bar.style.left))
      .toEqual(["0%", "80%"]);
    expect(screen.getByText("Focused")).toBeInTheDocument();
    expect(screen.queryByText("Nausea")).not.toBeInTheDocument();
  });

  it("invites the person to keep logging when nothing is found", async () => {
    getPatterns.mockResolvedValue(empty);

    render(<InsightsPage />);

    expect(await screen.findByText(/No clear pattern yet/)).toBeInTheDocument();
    expect(screen.getByText(/No usual days found yet/)).toBeInTheDocument();
    expect(screen.queryByText("Usual energy")).not.toBeInTheDocument();
  });

  it("says when energy is steady", async () => {
    getPatterns.mockResolvedValue({ ...found, energyStatus: "STEADY", energyStretches: [] });

    render(<InsightsPage />);

    expect(await screen.findByText("Your energy looks fairly steady across your cycle."))
      .toBeInTheDocument();
  });

  it("shows the backend's message when loading fails", async () => {
    getPatterns.mockRejectedValue(new ApiError("Something went wrong.", 500));

    render(<InsightsPage />);

    expect(await screen.findByRole("alert"))
      .toHaveTextContent("Could not load your insights: Something went wrong.");
  });
});
