import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import DashboardPage from "./DashboardPage";
import { getPrediction } from "../services/predictionService";
import { getSymptomLogs } from "../services/symptomLogService";
import { saveEnergyLog } from "../services/energyLogService";
import { getPatterns } from "../services/patternService";
import { ApiError } from "../services/apiClient";
import { recordStillLate } from "../services/cycleHistoryService";

vi.mock("../services/predictionService", () => ({ getPrediction: vi.fn() }));
vi.mock("../services/cycleHistoryService", () => ({
  getCurrentCycle: vi.fn(() => Promise.resolve({ id: 1, actualStartDate: "2026-08-02" })),
  recordPeriodEnd: vi.fn(),
  recordPeriodStart: vi.fn(),
  recordStillLate: vi.fn(() => Promise.resolve({})),
}));
vi.mock("../services/symptomLogService", () => ({
  getSymptomOptions: vi.fn(() => Promise.resolve([
    { label: "Focused", positive: true },
    { label: "Cramps", positive: false },
  ])),
  getSymptomLogs: vi.fn(),
  addSymptomLog: vi.fn(),
  deleteSymptomLog: vi.fn(),
}));
vi.mock("../services/patternService", () => ({ getPatterns: vi.fn() }));
vi.mock("../services/energyLogService", () => ({
  getEnergyLogs: vi.fn(() => Promise.resolve([])),
  saveEnergyLog: vi.fn(),
  deleteEnergyLog: vi.fn(),
}));

// The nutrition plate has its own behaviour; only the phase it receives matters here
vi.mock("../components/nutrition/NutritionPlate", () => ({
  default: ({ phase }) => <p>Nutrition for {phase}</p>,
}));

const noPatterns = {
  cycleLength: 28,
  completedCycles: 0,
  energyStatus: "NOT_ENOUGH_DATA",
  averageEnergy: null,
  energyDays: [],
  energyEntries: [],
  energyStretches: [],
  symptomPatterns: [],
};

// Today is 2026-12-26 in every test; only Date is faked
beforeEach(() => {
  vi.useFakeTimers({ toFake: ["Date"] });
  vi.setSystemTime(new Date(2026, 11, 26, 12, 0));
  getSymptomLogs.mockResolvedValue([]);
  getPatterns.mockResolvedValue(noPatterns);
});

afterEach(() => {
  vi.useRealTimers();
  vi.clearAllMocks();
});

// A NORMAL prediction for day 10 of a cycle that started 2026-12-17
function prediction(overrides = {}) {
  return {
    cycleDay: 10,
    phase: "Follicular",
    cycleLength: 28,
    periodLength: 5,
    phasePeriodLength: 5,
    predictedStartDate: "2027-01-14",
    predictionState: "NORMAL",
    expectedStartDate: "2027-01-14",
    ghostThresholdDate: "2027-01-29",
    projectedCycleDay: null,
    projectedPhase: null,
    projections: [
      { startDate: "2027-01-14", periodEndDate: "2027-01-18" },
      { startDate: "2027-02-11", periodEndDate: "2027-02-15" },
      { startDate: "2027-03-11", periodEndDate: "2027-03-15" },
    ],
    cycleStartDate: "2026-12-17",
    daysLate: 0,
    ovulationDay: 15,
    ghostPromptDue: false,
    projectionsHidden: false,
    ...overrides,
  };
}

function renderDashboard() {
  return render(
    <MemoryRouter>
      <DashboardPage />
    </MemoryRouter>
  );
}

describe("DashboardPage", () => {
  it("shows the confirmed cycle start and the next predicted period", async () => {
    getPrediction.mockResolvedValue(prediction());

    renderDashboard();

    expect(await screen.findByText("Cycle Start Date: 12/17/2026")).toBeInTheDocument();
    expect(screen.getByText("Next period expected: 01/14/2027")).toBeInTheDocument();
    expect(screen.getByText("Current Phase: Follicular")).toBeInTheDocument();
    expect(screen.getByText("Nutrition for Follicular")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Log period" }))
      .toHaveAttribute("href", "/calendar?date=2026-12-26");
  });

  it("shows how late the period is when EXTENDED", async () => {
    getPrediction.mockResolvedValue(prediction({
      cycleDay: 33,
      phase: "Luteal",
      predictionState: "EXTENDED",
      cycleStartDate: "2026-11-24",
      expectedStartDate: "2026-12-22",
      daysLate: 4,
      projections: [
        { startDate: "2026-12-26", periodEndDate: "2026-12-30" },
        { startDate: "2027-01-23", periodEndDate: "2027-01-27" },
        { startDate: "2027-02-20", periodEndDate: "2027-02-24" },
      ],
    }));

    renderDashboard();

    expect(await screen.findByText("Period expected 12/22/2026 · 4 days late")).toBeInTheDocument();
    // One period line per state: no separate "next period" line
    expect(screen.queryByText(/Next period/)).not.toBeInTheDocument();
    expect(screen.getByText("Current Phase: Luteal")).toBeInTheDocument();
    expect(screen.getByText("Day 33 · period 4 days late")).toBeInTheDocument();
  });

  it("leads with the estimated phase in GHOST and keeps the actual cycle day visible", async () => {
    getPrediction.mockResolvedValue(prediction({
      cycleDay: 147,
      phase: "Luteal",
      predictionState: "GHOST",
      cycleStartDate: "2026-08-02",
      expectedStartDate: "2026-08-30",
      daysLate: 118,
      projectedCycleDay: 2,
      projectedPhase: "Menstrual",
      projections: [
        { startDate: "2026-12-25", periodEndDate: "2026-12-29" },
        { startDate: "2027-01-22", periodEndDate: "2027-01-26" },
      ],
      ghostPromptDue: true,
    }));

    renderDashboard();

    expect(await screen.findByText("Estimated Phase: Menstrual")).toBeInTheDocument();
    expect(screen.getByText("Estimated cycle day 2")).toBeInTheDocument();
    expect(screen.getByText("Actual cycle day 147 · period 118 days late")).toBeInTheDocument();
    expect(screen.getByText("Period expected 08/30/2026 · 118 days late")).toBeInTheDocument();
    expect(screen.queryByText(/next period/i)).not.toBeInTheDocument();
    expect(screen.getByText("Estimated Cycle Progress")).toBeInTheDocument();
    expect(screen.getByText("Based on your estimated phase.")).toBeInTheDocument();
    expect(screen.getByText("Nutrition for Menstrual")).toBeInTheDocument();
  });

  it("shows the Ghost prompt when due and reloads the prediction after an answer", async () => {
    const ghost = prediction({
      cycleDay: 147,
      phase: "Luteal",
      predictionState: "GHOST",
      expectedStartDate: "2026-08-30",
      daysLate: 118,
      projectedCycleDay: 2,
      projectedPhase: "Menstrual",
      ghostPromptDue: true,
    });
    const answered = { ...ghost, projectedCycleDay: null, projectedPhase: null,
      projections: [], ghostPromptDue: false, projectionsHidden: true };
    getPrediction.mockResolvedValueOnce(ghost).mockResolvedValueOnce(answered);

    renderDashboard();

    await userEvent.click(await screen.findByRole("button", { name: "It's still late" }));

    expect(recordStillLate).toHaveBeenCalledWith(1);
    expect(await screen.findByText("No estimate is shown while your period is late.")).toBeInTheDocument();
    expect(screen.queryByText(/Has it started\?/)).not.toBeInTheDocument();
    expect(getPrediction).toHaveBeenCalledTimes(2);
  });

  it("does not show the Ghost prompt when it is not due", async () => {
    getPrediction.mockResolvedValue(prediction());

    renderDashboard();

    await screen.findByText("Current Phase: Follicular");
    expect(screen.queryByText(/Has it started\?/)).not.toBeInTheDocument();
  });

  it("shows the actual phase and no estimate while a still-late answer is in effect", async () => {
    getPrediction.mockResolvedValue(prediction({
      cycleDay: 147,
      phase: "Luteal",
      predictionState: "GHOST",
      cycleStartDate: "2026-08-02",
      expectedStartDate: "2026-08-30",
      daysLate: 118,
      projections: [],
      projectionsHidden: true,
    }));

    renderDashboard();

    expect(await screen.findByText("Current Phase: Luteal")).toBeInTheDocument();
    expect(screen.getByText("No estimate is shown while your period is late.")).toBeInTheDocument();
    expect(screen.queryByText(/Estimated Phase/)).not.toBeInTheDocument();
    expect(screen.getByText("Nutrition for Luteal")).toBeInTheDocument();
  });

  it("logs energy for today", async () => {
    getPrediction.mockResolvedValue(prediction());
    saveEnergyLog.mockResolvedValue({ logDate: "2026-12-26", rating: 4 });

    renderDashboard();

    await userEvent.click(await screen.findByRole("button", { name: "4 High" }));

    expect(saveEnergyLog).toHaveBeenCalledWith("2026-12-26", 4);
    expect(screen.getByRole("button", { name: "4 High" })).toHaveAttribute("aria-pressed", "true");
    expect(screen.getByRole("button", { name: "Focused" })).toBeInTheDocument();
    // The new rating can change the patterns
    expect(getPatterns).toHaveBeenCalledTimes(2);
  });

  it("shows the person's own pattern and curve instead of general information", async () => {
    getPrediction.mockResolvedValue(prediction());
    getPatterns.mockResolvedValue({
      ...noPatterns,
      energyStatus: "PATTERN",
      averageEnergy: 3,
      energyDays: [{ cycleDay: 9, estimate: 4 }, { cycleDay: 10, estimate: 4.2 }],
      energyStretches: [{ fromDay: 9, toDay: 10, level: "HIGH", cycles: 4 }],
    });

    renderDashboard();

    expect(await screen.findByText("Your energy is usually higher around now.")).toBeInTheDocument();
    expect(screen.getByText("Your Usual Energy")).toBeInTheDocument();
    expect(screen.queryByText("How you might feel today")).not.toBeInTheDocument();
    // The same position as today's marker in the phase bar
    expect(screen.getByTestId("energy-today").style.left)
      .toBe(screen.getByTestId("phase-marker").style.left);
  });

  it("falls back to general information when the patterns cannot be loaded", async () => {
    getPrediction.mockResolvedValue(prediction());
    getPatterns.mockRejectedValue(new ApiError("Something went wrong.", 500));

    renderDashboard();

    expect(await screen.findByRole("alert"))
      .toHaveTextContent("Could not load your pattern: Something went wrong.");
    expect(screen.getByText("How you might feel today")).toBeInTheDocument();
  });

  it("still shows the cycle when the energy and symptom logs cannot be loaded", async () => {
    getPrediction.mockResolvedValue(prediction());
    getSymptomLogs.mockRejectedValue(new ApiError("Something went wrong.", 500));

    renderDashboard();

    expect(await screen.findByText("Current Phase: Follicular")).toBeInTheDocument();
    expect(await screen.findByRole("alert"))
      .toHaveTextContent("Could not load your log: Something went wrong.");
  });

  it("shows the backend's message when loading fails", async () => {
    getPrediction.mockRejectedValue(new ApiError("Could not reach the server. Please try again.", 0));

    renderDashboard();

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Could not load your cycle data: Could not reach the server. Please try again."
    );
  });
});
