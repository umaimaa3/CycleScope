import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";
import DayPanel from "./DayPanel";
import { ApiError } from "../../services/apiClient";

const TODAY = "2026-12-26";
const activeCycle = { id: 7, actualStartDate: "2026-12-01", actualEndDate: "2026-12-05" };
const cycleWithoutEnd = { ...activeCycle, actualEndDate: null };
// 15 days after the active cycle's start
const EARLIEST_START = "2026-12-16";

const dailyLogs = {
  options: [],
  energyLogs: [],
  symptomLogs: [],
  loading: false,
  loadError: null,
};

function renderPanel(props = {}) {
  const handlers = {
    onLogStart: vi.fn(() => Promise.resolve()),
    onLogEnd: vi.fn(() => Promise.resolve()),
    onUndoStart: vi.fn(() => Promise.resolve()),
    onClearEnd: vi.fn(() => Promise.resolve()),
    onAddEvent: vi.fn(() => Promise.resolve()),
    onEditEvent: vi.fn(() => Promise.resolve()),
    onDeleteEvent: vi.fn(() => Promise.resolve()),
  };

  render(
    <DayPanel
      date={TODAY}
      today={TODAY}
      day={undefined}
      activeCycle={activeCycle}
      earliestStart={EARLIEST_START}
      events={[]}
      dailyLogs={dailyLogs}
      {...handlers}
      {...props}
    />
  );

  return { ...handlers, ...props };
}

afterEach(() => {
  vi.restoreAllMocks();
});

describe("DayPanel", () => {
  it("describes confirmed and estimated cycle information", () => {
    renderPanel({
      day: { date: TODAY, phase: "Menstrual", phaseProjected: true, periodDay: true,
        periodProjected: true, lateDay: true },
    });

    expect(screen.getByText("Estimated: Menstrual · estimated period day · period late"))
      .toBeInTheDocument();
  });

  it("offers no period actions for a future date", () => {
    renderPanel({ date: "2026-12-27" });

    expect(screen.queryByRole("button", { name: "Log period start" })).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Period ended on this day" })).not.toBeInTheDocument();
    expect(screen.getByRole("textbox", { name: "New task" })).toBeInTheDocument();
  });

  it("offers energy and symptoms for a past date, with symptoms closed at first", () => {
    renderPanel({ date: "2026-12-20" });

    expect(screen.getByRole("group", { name: "Energy" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Log symptoms" })).toBeInTheDocument();
  });

  it("does not offer energy or symptoms for a future date", () => {
    renderPanel({ date: "2026-12-27" });

    expect(screen.queryByRole("group", { name: "Energy" })).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Log symptoms" })).not.toBeInTheDocument();
  });

  it("offers no period actions before the active cycle's start", () => {
    renderPanel({ date: "2026-11-30" });

    expect(screen.queryByRole("button", { name: "Log period start" })).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Period ended on this day" })).not.toBeInTheDocument();
  });

  it("does not offer another period end once one is logged", () => {
    renderPanel({ date: "2026-12-12" });

    expect(screen.queryByRole("button", { name: "Period ended on this day" })).not.toBeInTheDocument();
  });

  it("offers only the period end inside the current period", () => {
    renderPanel({ date: "2026-12-03", activeCycle: cycleWithoutEnd });

    expect(screen.queryByRole("button", { name: "Log period start" })).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Period ended on this day" })).toBeInTheDocument();
  });

  it("offers no new start after the period but before the earliest start date", () => {
    renderPanel({ date: "2026-12-10" });

    expect(screen.queryByRole("button", { name: "Log period start" })).not.toBeInTheDocument();
    expect(screen.queryByText(/can start/)).not.toBeInTheDocument();
  });

  it("offers a new start from the earliest start date", () => {
    renderPanel({ date: EARLIEST_START });

    expect(screen.getByRole("button", { name: "Log period start" })).toBeInTheDocument();
  });

  it("logs a period start with the uncertain flag", async () => {
    const { onLogStart } = renderPanel();

    await userEvent.click(screen.getByLabelText("I am unsure about this date"));
    await userEvent.click(screen.getByRole("button", { name: "Log period start" }));

    expect(onLogStart).toHaveBeenCalledWith(TODAY, true);
  });

  it("logs a period end for the active cycle", async () => {
    const { onLogEnd } = renderPanel({ date: "2026-12-06", activeCycle: cycleWithoutEnd });

    await userEvent.click(screen.getByRole("button", { name: "Period ended on this day" }));

    expect(onLogEnd).toHaveBeenCalledWith("2026-12-06");
  });

  it("offers any date when no cycle has been logged", () => {
    renderPanel({ activeCycle: null, earliestStart: null, date: "2026-01-01" });

    expect(screen.getByRole("button", { name: "Log period start" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Period ended on this day" })).not.toBeInTheDocument();
  });

  it("undoes the active cycle's start only after confirmation", async () => {
    const confirm = vi.spyOn(window, "confirm").mockReturnValueOnce(false).mockReturnValueOnce(true);
    const { onUndoStart } = renderPanel({ date: "2026-12-01" });

    const undo = screen.getByRole("button", { name: "Undo this period start" });
    await userEvent.click(undo);
    expect(onUndoStart).not.toHaveBeenCalled();

    await userEvent.click(undo);
    expect(onUndoStart).toHaveBeenCalled();
    expect(confirm).toHaveBeenCalledTimes(2);
  });

  it("clears the active cycle's period end on its end date", async () => {
    const { onClearEnd } = renderPanel({ date: "2026-12-05" });

    await userEvent.click(screen.getByRole("button", { name: "Clear this period end" }));

    expect(onClearEnd).toHaveBeenCalled();
  });

  it("shows the backend's message when an action fails", async () => {
    renderPanel({
      onLogStart: vi.fn(() => Promise.reject(
        new ApiError("actualStartDate must be after the latest recorded period start.", 400)
      )),
    });

    await userEvent.click(screen.getByRole("button", { name: "Log period start" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "actualStartDate must be after the latest recorded period start."
    );
  });

  it("adds, edits, and deletes tasks", async () => {
    const { onAddEvent, onEditEvent, onDeleteEvent } = renderPanel({
      events: [{ id: 3, eventDate: TODAY, eventText: "Dentist" }],
    });

    await userEvent.type(screen.getByRole("textbox", { name: "New task" }), "Gym");
    await userEvent.click(screen.getByRole("button", { name: "Add" }));
    expect(onAddEvent).toHaveBeenCalledWith(TODAY, "Gym");

    await userEvent.click(screen.getByRole("button", { name: "Edit Dentist" }));
    const editBox = screen.getByRole("textbox", { name: "Edit task" });
    await userEvent.clear(editBox);
    await userEvent.type(editBox, "Dentist 3pm");
    await userEvent.click(screen.getByRole("button", { name: "Save" }));
    expect(onEditEvent).toHaveBeenCalledWith(3, "Dentist 3pm");

    await userEvent.click(screen.getByRole("button", { name: "Delete Dentist" }));
    expect(onDeleteEvent).toHaveBeenCalledWith(3);
  });
});
