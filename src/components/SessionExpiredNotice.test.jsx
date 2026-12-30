import { fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { SESSION_EXPIRED_KEY } from "../services/apiClient";
import SessionExpiredNotice from "./SessionExpiredNotice";

afterEach(() => {
  sessionStorage.clear();
});

describe("SessionExpiredNotice", () => {
  it("shows nothing when no session has expired", () => {
    render(<SessionExpiredNotice />);

    expect(screen.queryByRole("status")).not.toBeInTheDocument();
  });

  it("explains the new session until it is dismissed", () => {
    sessionStorage.setItem(SESSION_EXPIRED_KEY, String(Date.now()));
    render(<SessionExpiredNotice />);

    expect(screen.getByRole("status")).toHaveTextContent("Your demo session expired");

    fireEvent.click(screen.getByRole("button", { name: "Dismiss" }));

    expect(screen.queryByRole("status")).not.toBeInTheDocument();
    expect(sessionStorage.getItem(SESSION_EXPIRED_KEY)).toBeNull();
  });
});
