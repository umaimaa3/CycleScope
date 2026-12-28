import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import InputPage from "./InputPage";
import { getCycleData, saveCycleData } from "../services/cycleService";
import { ApiError } from "../services/apiClient";

vi.mock("../services/cycleService", () => ({
  getCycleData: vi.fn(),
  saveCycleData: vi.fn(),
}));

afterEach(() => {
  vi.clearAllMocks();
});

const savedSetup = { cycleLength: 30, periodLength: 6, lastPeriod: "2026-12-01" };

function renderPage() {
  render(
    <MemoryRouter initialEntries={["/setup"]}>
      <Routes>
        <Route path="/setup" element={<InputPage />} />
        <Route path="/" element={<p>Dashboard</p>} />
      </Routes>
    </MemoryRouter>
  );
}

describe("InputPage", () => {
  it("saves the setup and returns to the Dashboard", async () => {
    getCycleData.mockResolvedValue(savedSetup);
    saveCycleData.mockResolvedValue(savedSetup);
    renderPage();

    await userEvent.click(await screen.findByRole("button", { name: "Save Cycle" }));

    expect(saveCycleData).toHaveBeenCalledWith(savedSetup);
    expect(await screen.findByText("Dashboard")).toBeInTheDocument();
  });

  it("shows the backend's message and stays on the page when saving fails", async () => {
    getCycleData.mockResolvedValue(savedSetup);
    saveCycleData.mockRejectedValue(
      new ApiError("cycleLength must be between 15 and 60.", 400)
    );
    renderPage();

    await userEvent.click(await screen.findByRole("button", { name: "Save Cycle" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Could not save: cycleLength must be between 15 and 60."
    );
    expect(screen.queryByText("Dashboard")).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Save Cycle" })).toBeEnabled();
  });

  it("shows a loading error and still offers the form", async () => {
    getCycleData.mockRejectedValue(new ApiError("Could not reach the server.", 0));
    renderPage();

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Could not load your saved setup: Could not reach the server."
    );
    expect(screen.getByRole("button", { name: "Save Cycle" })).toBeInTheDocument();
  });
});
