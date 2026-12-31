import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import CalendarPage from "./CalendarPage";
import { getPrediction } from "../services/predictionService";
import { getCalendarDays } from "../services/calendarDayService";
import { getAllCycles, getCurrentCycle, recordPeriodStart } from "../services/cycleHistoryService";
import { getCalendarEvents } from "../services/calendarService";

vi.mock("../services/predictionService", () => ({ getPrediction: vi.fn() }));
vi.mock("../services/calendarDayService", () => ({ getCalendarDays: vi.fn() }));
vi.mock("../services/cycleHistoryService", () => ({
  getAllCycles: vi.fn(),
  getCurrentCycle: vi.fn(),
  recordPeriodStart: vi.fn(),
  recordPeriodEnd: vi.fn(),
  undoLatestPeriodStart: vi.fn(),
  clearPeriodEnd: vi.fn(),
}));
vi.mock("../services/calendarService", () => ({
  getCalendarEvents: vi.fn(),
  addCalendarEvent: vi.fn(),
  updateCalendarEvent: vi.fn(),
  deleteCalendarEvent: vi.fn(),
}));
vi.mock("../services/energyLogService", () => ({
  getEnergyLogs: vi.fn(() => Promise.resolve([{ logDate: "2026-12-26", rating: 2 }])),
  saveEnergyLog: vi.fn(),
  deleteEnergyLog: vi.fn(),
}));
vi.mock("../services/symptomLogService", () => ({
  getSymptomOptions: vi.fn(() => Promise.resolve([])),
  getSymptomLogs: vi.fn(() => Promise.resolve([])),
  addSymptomLog: vi.fn(),
  deleteSymptomLog: vi.fn(),
}));

const activeCycle = { id: 1, actualStartDate: "2026-12-01", actualEndDate: null };

function prediction(overrides = {}) {
  return {
    predictionState: "NORMAL",
    cycleStartDate: "2026-12-01",
    earliestNextStartDate: "2026-12-16",
    projectionsHidden: false,
    projections: [
      { startDate: "2026-12-29", periodEndDate: "2027-01-02" },
      { startDate: "2027-01-26", periodEndDate: "2027-01-30" },
      { startDate: "2027-02-23", periodEndDate: "2027-02-27" },
    ],
    ...overrides,
  };
}

// Returns an entry for every requested date; a few dates carry cycle information
function calendarDays(from, to) {
  const special = {
    "2026-12-01": { phase: "Menstrual", phaseProjected: false, periodDay: true, periodProjected: false },
    "2026-12-02": { phase: "Menstrual", phaseProjected: false, periodDay: true, periodProjected: true },
    "2026-12-29": { phase: "Menstrual", phaseProjected: true, periodDay: true, periodProjected: true },
  };
  const days = [];
  for (let date = new Date(from); date <= new Date(to); date.setUTCDate(date.getUTCDate() + 1)) {
    const key = date.toISOString().slice(0, 10);
    days.push({ date: key, phase: null, phaseProjected: false, periodDay: false,
      periodProjected: false, lateDay: false, ...special[key] });
  }
  return Promise.resolve(days);
}

beforeEach(() => {
  vi.useFakeTimers({ toFake: ["Date"] });
  vi.setSystemTime(new Date(2026, 11, 26, 12, 0));
  getPrediction.mockResolvedValue(prediction());
  getCurrentCycle.mockResolvedValue(activeCycle);
  getAllCycles.mockResolvedValue([activeCycle]);
  getCalendarEvents.mockResolvedValue([{ id: 5, eventDate: "2026-12-26", eventText: "Dentist" }]);
  getCalendarDays.mockImplementation(calendarDays);
});

afterEach(() => {
  vi.useRealTimers();
  vi.clearAllMocks();
});

function renderCalendar(path = "/calendar") {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <CalendarPage />
    </MemoryRouter>
  );
}

describe("CalendarPage", () => {
  it("shows the selected date's energy rating", async () => {
    renderCalendar();

    expect(await screen.findByRole("button", { name: "2 Low" })).toHaveAttribute("aria-pressed", "true");
  });

  it("requests the six-week grid for the current month", async () => {
    renderCalendar();

    expect(await screen.findByText("December 2026")).toBeInTheDocument();
    // December 2026 starts on a Tuesday, so the grid starts on Sunday Nov 29
    expect(getCalendarDays).toHaveBeenCalledWith("2026-11-29", "2027-01-09");
  });

  it("shows logged and estimated period days differently", async () => {
    renderCalendar();
    await screen.findByText("December 2026");

    expect((await screen.findByTestId("day-2026-12-01")).style.borderStyle).toBe("solid");
    expect(screen.getByTestId("day-2026-12-02").style.borderStyle).toBe("dashed");
    expect(screen.getByTestId("day-2026-12-29").style.borderStyle).toBe("dashed");
  });

  it("fades only the days outside the shown month, not future days", async () => {
    renderCalendar();
    const past = await screen.findByTestId("day-2026-12-01");
    const future = screen.getByTestId("day-2026-12-29");

    // Wait for the phases, which load after the grid
    expect(await screen.findAllByText("Menstrual")).not.toHaveLength(0);
    expect(future.style.background).toBe(past.style.background);
    expect(future.style.opacity).toBe("1");
    expect(screen.getByTestId("day-2026-11-29").style.opacity).toBe("0.45");
  });

  it("shows calendar events on their date and in the panel", async () => {
    renderCalendar();

    expect(await screen.findAllByText(/Dentist/)).toHaveLength(2);
  });

  it("offers logging a first period start when no cycle has been logged", async () => {
    // With no history, the prediction starts from the setup date
    getAllCycles.mockResolvedValue([]);
    getCurrentCycle.mockResolvedValue(null);
    getPrediction.mockResolvedValue(prediction({
      cycleStartDate: "2026-11-20", earliestNextStartDate: null,
    }));

    renderCalendar("/calendar?date=2026-12-26");

    expect(await screen.findByRole("button", { name: "Log period start" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Period ended on this day" })).not.toBeInTheDocument();
  });

  it("selects the date given in the address", async () => {
    renderCalendar("/calendar?date=2026-12-02");

    expect(await screen.findByRole("heading", { name: "12/02/2026" })).toBeInTheDocument();
  });

  it("moves between months within the allowed range", async () => {
    renderCalendar();
    await screen.findByText("December 2026");

    // The first logged cycle is in December, so there is no earlier month
    expect(screen.getByRole("button", { name: "Previous month" })).toBeDisabled();

    const next = screen.getByRole("button", { name: "Next month" });
    await userEvent.click(next);
    expect(screen.getByText("January 2027")).toBeInTheDocument();
    expect(getCalendarDays).toHaveBeenLastCalledWith("2026-12-27", "2027-02-06");

    // The last projected period ends in February
    await userEvent.click(next);
    expect(screen.getByText("February 2027")).toBeInTheDocument();
    expect(next).toBeDisabled();
  });

  it("explains that no estimates are shown while a still-late answer is in effect", async () => {
    getPrediction.mockResolvedValue(prediction({
      predictionState: "GHOST", projectionsHidden: true, projections: [],
    }));

    renderCalendar();

    expect(await screen.findByRole("status")).toHaveTextContent(
      "Your period is late, so no estimates are shown."
    );
    expect(screen.getByRole("button", { name: "Next month" })).toBeDisabled();
  });

  it("reloads the calendar after a period start is logged", async () => {
    recordPeriodStart.mockResolvedValue({});
    renderCalendar();

    await userEvent.click(await screen.findByRole("button", { name: "Log period start" }));

    expect(recordPeriodStart).toHaveBeenCalledWith("2026-12-26", false);
    await vi.waitFor(() => expect(getPrediction).toHaveBeenCalledTimes(2));
    expect(getCalendarDays.mock.calls.length).toBeGreaterThanOrEqual(2);
  });

  it("shows the backend's message when loading fails", async () => {
    getPrediction.mockRejectedValue(new Error("Could not reach the server. Please try again."));

    renderCalendar();

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Could not load your calendar: Could not reach the server. Please try again."
    );
  });
});
