import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import DailyLog from "./DailyLog";
import { ApiError } from "../services/apiClient";

const DATE = "2026-12-26";

function renderLog(overrides = {}, props = {}) {
  const logs = {
    options: [
      { label: "Mood changes", positive: false },
      { label: "Focused", positive: true },
    ],
    energyLogs: [],
    symptomLogs: [],
    loading: false,
    loadError: null,
    saveEnergy: vi.fn(() => Promise.resolve()),
    removeEnergy: vi.fn(() => Promise.resolve()),
    addSymptom: vi.fn(() => Promise.resolve()),
    removeSymptom: vi.fn(() => Promise.resolve()),
    ...overrides,
  };

  render(<DailyLog date={DATE} logs={logs} {...props} />);
  return logs;
}

const button = (name) => screen.getByRole("button", { name });

describe("DailyLog", () => {
  it("saves energy with one click", async () => {
    const logs = renderLog();

    await userEvent.click(button("4 High"));

    expect(logs.saveEnergy).toHaveBeenCalledWith(DATE, 4);
  });

  it("shows only this date's rating, and removes it when it is chosen again", async () => {
    const logs = renderLog({
      energyLogs: [{ logDate: "2026-12-25", rating: 1 }, { logDate: DATE, rating: 2 }],
    });

    expect(button("1 Very low")).toHaveAttribute("aria-pressed", "false");
    expect(button("2 Low")).toHaveAttribute("aria-pressed", "true");

    await userEvent.click(button("2 Low"));

    expect(logs.removeEnergy).toHaveBeenCalledWith(DATE);
    expect(logs.saveEnergy).not.toHaveBeenCalled();
  });

  it("lists symptoms in the group the backend gives them", () => {
    renderLog();

    const good = within(screen.getByRole("group", { name: "Feeling good" }));
    const notSoGood = within(screen.getByRole("group", { name: "Not so good" }));

    expect(good.getByRole("button", { name: "Focused" })).toBeInTheDocument();
    expect(good.queryByRole("button", { name: "Mood changes" })).not.toBeInTheDocument();
    expect(notSoGood.getByRole("button", { name: "Mood changes" })).toBeInTheDocument();
  });

  it("saves a symptom once its strength is chosen", async () => {
    const logs = renderLog();

    await userEvent.click(button("Mood changes"));
    expect(logs.addSymptom).not.toHaveBeenCalled();

    const strength = screen.getByRole("group", { name: "Mood changes strength" });
    expect(strength).toHaveTextContent("Mood changesA little12345A lot");
    await userEvent.click(within(strength).getByRole("button", { name: "3" }));

    expect(logs.addSymptom).toHaveBeenCalledWith(DATE, "Mood changes", 3);
    expect(screen.queryByRole("group", { name: "Mood changes strength" })).not.toBeInTheDocument();
  });

  it("shows a logged symptom's strength and removes it when chosen", async () => {
    const logs = renderLog({
      symptomLogs: [{ id: 9, logDate: DATE, symptom: "Focused", intensity: 4 }],
    });

    expect(button("Remove Focused")).toHaveTextContent("Focused • 4 ×");
    await userEvent.click(button("Remove Focused"));

    expect(logs.removeSymptom).toHaveBeenCalledWith(9);
  });

  it("shows the backend's message and keeps the strength open when saving fails", async () => {
    renderLog({ addSymptom: vi.fn(() => Promise.reject(new ApiError("Not saved.", 400))) });

    await userEvent.click(button("Focused"));
    await userEvent.click(button("5"));

    expect(await screen.findByRole("alert")).toHaveTextContent("Not saved.");
    expect(screen.getByRole("group", { name: "Focused strength" })).toBeInTheDocument();
  });

  it("keeps symptoms closed until asked for when collapsed", async () => {
    renderLog(
      { symptomLogs: [{ id: 9, logDate: DATE, symptom: "Focused", intensity: 4 }] },
      { collapseSymptoms: true }
    );

    expect(screen.queryByRole("group", { name: "Feeling good" })).not.toBeInTheDocument();

    await userEvent.click(button("Symptoms (1 logged)"));

    expect(screen.getByRole("group", { name: "Feeling good" })).toBeInTheDocument();
  });
});
