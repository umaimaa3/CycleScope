import { fireEvent, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import GhostPrompt from "./GhostPrompt";
import {
  getCurrentCycle,
  recordPeriodEnd,
  recordPeriodStart,
  recordStillLate,
} from "../services/cycleHistoryService";
import { ApiError } from "../services/apiClient";

vi.mock("../services/cycleHistoryService", () => ({
  getCurrentCycle: vi.fn(),
  recordPeriodEnd: vi.fn(),
  recordPeriodStart: vi.fn(),
  recordStillLate: vi.fn(),
}));

const prediction = {
  expectedStartDate: "2026-08-30",
  daysLate: 118,
  earliestNextStartDate: "2026-08-16",
};

const cycleWithoutEnd = { id: 7, actualStartDate: "2026-08-01", actualEndDate: null };

// Today is 2026-12-26; only Date is faked
beforeEach(() => {
  vi.useFakeTimers({ toFake: ["Date"] });
  vi.setSystemTime(new Date(2026, 11, 26, 12, 0));
});

afterEach(() => {
  vi.useRealTimers();
  vi.clearAllMocks();
});

async function renderPrompt(activeCycle) {
  getCurrentCycle.mockResolvedValue(activeCycle);
  const onChange = vi.fn();
  render(<GhostPrompt prediction={prediction} onChange={onChange} />);
  await screen.findByText(/Has it started\?/);
  return onChange;
}

describe("GhostPrompt", () => {
  it("asks whether the late period has started", async () => {
    await renderPrompt(cycleWithoutEnd);

    expect(screen.getByText(
      "Your period was expected on 08/30/2026 and is 118 days late. Has it started?"
    )).toBeInTheDocument();
  });

  it("records a still-late answer", async () => {
    recordStillLate.mockResolvedValue({});
    const onChange = await renderPrompt(cycleWithoutEnd);

    await userEvent.click(screen.getByRole("button", { name: "It's still late" }));

    expect(recordStillLate).toHaveBeenCalledWith(7);
    expect(onChange).toHaveBeenCalled();
  });

  it("asks for the missing period end before the new start", async () => {
    recordPeriodEnd.mockResolvedValue({});
    recordPeriodStart.mockResolvedValue({});
    const onChange = await renderPrompt(cycleWithoutEnd);

    await userEvent.click(screen.getByRole("button", { name: "It started, I didn't log it" }));

    const endInput = screen.getByLabelText(/started 08\/01\/2026\) end\?/);
    expect(endInput).toHaveAttribute("min", "2026-08-01");
    expect(endInput).toHaveAttribute("max", "2026-12-26");
    fireEvent.change(endInput, { target: { value: "2026-08-06" } });
    await userEvent.click(screen.getByRole("button", { name: "Save end date" }));

    expect(recordPeriodEnd).toHaveBeenCalledWith(7, "2026-08-06");
    expect(onChange).not.toHaveBeenCalled();

    const startInput = screen.getByLabelText("When did your period start?");
    expect(startInput).toHaveAttribute("min", "2026-08-16");
    fireEvent.change(startInput, { target: { value: "2026-12-24" } });
    await userEvent.click(screen.getByLabelText("I am unsure about this date"));
    await userEvent.click(screen.getByRole("button", { name: "Log period start" }));

    expect(recordPeriodStart).toHaveBeenCalledWith("2026-12-24", true);
    expect(onChange).toHaveBeenCalled();
  });

  it("can skip the period end", async () => {
    recordPeriodStart.mockResolvedValue({});
    await renderPrompt(cycleWithoutEnd);

    await userEvent.click(screen.getByRole("button", { name: "It started, I didn't log it" }));
    await userEvent.click(screen.getByRole("button", { name: "Skip, I don't remember" }));
    await userEvent.click(screen.getByRole("button", { name: "Log period start" }));

    expect(recordPeriodEnd).not.toHaveBeenCalled();
    expect(recordPeriodStart).toHaveBeenCalledWith("2026-12-26", false);
  });

  it("goes straight to the start when the period end is already logged", async () => {
    await renderPrompt({ ...cycleWithoutEnd, actualEndDate: "2026-08-05" });

    await userEvent.click(screen.getByRole("button", { name: "It started, I didn't log it" }));

    expect(screen.getByLabelText("When did your period start?")).toBeInTheDocument();
  });

  it("offers only logging a start when no cycle has been logged", async () => {
    getCurrentCycle.mockResolvedValue(null);
    const onChange = vi.fn();
    render(<GhostPrompt prediction={{ ...prediction, earliestNextStartDate: null }} onChange={onChange} />);
    await screen.findByText(/Has it started\?/);

    expect(screen.queryByRole("button", { name: "It's still late" })).not.toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "It started, I didn't log it" }));
    expect(screen.getByLabelText("When did your period start?")).not.toHaveAttribute("min");
  });

  it("shows the backend's message when saving fails", async () => {
    recordPeriodStart.mockRejectedValue(
      new ApiError("actualStartDate must be after the latest recorded period start.", 400)
    );
    const onChange = await renderPrompt({ ...cycleWithoutEnd, actualEndDate: "2026-08-05" });

    await userEvent.click(screen.getByRole("button", { name: "It started, I didn't log it" }));
    await userEvent.click(screen.getByRole("button", { name: "Log period start" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "actualStartDate must be after the latest recorded period start."
    );
    expect(onChange).not.toHaveBeenCalled();
  });
});
