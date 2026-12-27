import { render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import NutritionPage from "./NutritionPage";
import { getPrediction } from "../services/predictionService";
import { ApiError } from "../services/apiClient";
import { nutritionData } from "../data/nutritionData";

vi.mock("../services/predictionService", () => ({ getPrediction: vi.fn() }));

afterEach(() => {
  vi.clearAllMocks();
});

const ghostPrediction = {
  phase: "Luteal",
  cycleDay: 148,
  predictionState: "GHOST",
  projectedPhase: "Menstrual",
  projectedCycleDay: 3,
  periodLength: 7,
  phasePeriodLength: 7,
};

describe("NutritionPage", () => {
  it("uses the estimated phase in GHOST, labelled as an estimate", async () => {
    getPrediction.mockResolvedValue(ghostPrediction);

    render(<NutritionPage />);

    expect(await screen.findByText(nutritionData.Menstrual.overview)).toBeInTheDocument();
    expect(screen.getByText("Based on your estimated phase (Menstrual).")).toBeInTheDocument();
  });

  it("uses the actual phase while projections are hidden", async () => {
    getPrediction.mockResolvedValue({
      ...ghostPrediction, projectedPhase: null, projectedCycleDay: null,
    });

    render(<NutritionPage />);

    expect(await screen.findByText(nutritionData.Luteal.overview)).toBeInTheDocument();
    expect(screen.queryByText(/estimated phase/)).not.toBeInTheDocument();
  });

  it("uses the actual phase outside GHOST", async () => {
    getPrediction.mockResolvedValue({
      ...ghostPrediction, predictionState: "NORMAL", phase: "Follicular",
      projectedPhase: null, projectedCycleDay: null,
    });

    render(<NutritionPage />);

    expect(await screen.findByText(nutritionData.Follicular.overview)).toBeInTheDocument();
  });

  it("shows the backend's message when loading fails", async () => {
    getPrediction.mockRejectedValue(new ApiError("Could not reach the server. Please try again.", 0));

    render(<NutritionPage />);

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Could not load your cycle data: Could not reach the server. Please try again."
    );
  });
});
