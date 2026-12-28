import { describe, expect, it } from "vitest";
import { fireEvent, render, screen } from "@testing-library/react";
import NutritionPlate from "./NutritionPlate";

function clickFruitsAndVegetables() {
  // jsdom reports a zero-size plate, so any click right of x = 0 is the right half.
  fireEvent.click(screen.getByText("🥦 Fruits & Veg"), { clientX: 1, clientY: 0 });
}

describe("NutritionPlate", () => {
  it("shows three suggestions and three drinks for the clicked section", () => {
    render(<NutritionPlate phase="Menstrual" />);

    clickFruitsAndVegetables();

    expect(screen.getByRole("heading", { name: "🥦 Fruits & Vegetables" })).toBeInTheDocument();
    expect(screen.getAllByRole("listitem")).toHaveLength(6);
  });

  it("closes the open section when the phase changes", () => {
    const { rerender } = render(<NutritionPlate phase="Menstrual" />);
    clickFruitsAndVegetables();

    rerender(<NutritionPlate phase="Luteal" />);

    expect(screen.queryByRole("heading", { name: "🥦 Fruits & Vegetables" })).not.toBeInTheDocument();
    expect(screen.queryAllByRole("listitem")).toHaveLength(0);
  });
});
