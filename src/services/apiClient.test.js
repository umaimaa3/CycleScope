import { afterEach, describe, expect, it, vi } from "vitest";
import { API_BASE_URL, ApiError, apiRequest } from "./apiClient";

// Builds a fetch Response with an optional JSON or text body
function response(status, body, contentType = "application/json") {
  const text = body === undefined ? "" : typeof body === "string" ? body : JSON.stringify(body);
  return new Response(text || null, {
    status,
    headers: text ? { "Content-Type": contentType } : {},
  });
}

function mockFetch(result) {
  const fetchMock = vi.fn(() =>
    result instanceof Error ? Promise.reject(result) : Promise.resolve(result)
  );
  vi.stubGlobal("fetch", fetchMock);
  return fetchMock;
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("apiRequest", () => {
  it("sends a GET request to the backend and returns the JSON body", async () => {
    const fetchMock = mockFetch(response(200, { phase: "Luteal" }));

    await expect(apiRequest("/api/prediction")).resolves.toEqual({ phase: "Luteal" });

    expect(fetchMock).toHaveBeenCalledWith(`${API_BASE_URL}/api/prediction`, { method: "GET" });
  });

  it("sends a JSON body with its content type", async () => {
    const fetchMock = mockFetch(response(200, { id: 1 }));

    await apiRequest("/api/cycle-history/start", {
      method: "POST",
      body: { actualStartDate: "2026-12-25" },
    });

    expect(fetchMock).toHaveBeenCalledWith(`${API_BASE_URL}/api/cycle-history/start`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: '{"actualStartDate":"2026-12-25"}',
    });
  });

  it("returns null when the response has no body", async () => {
    mockFetch(response(200));

    await expect(apiRequest("/api/cycle-history/1", { method: "DELETE" })).resolves.toBeNull();
  });

  it("throws the backend's ProblemDetail message with the status", async () => {
    mockFetch(response(409, {
      status: 409,
      detail: "A period end can only be recorded for the active cycle.",
    }, "application/problem+json"));

    const error = await apiRequest("/api/cycle-history/1/end", { method: "POST", body: {} })
      .catch((e) => e);

    expect(error).toBeInstanceOf(ApiError);
    expect(error.status).toBe(409);
    expect(error.message).toBe("A period end can only be recorded for the active cycle.");
  });

  it("uses a general message when the error has no detail", async () => {
    mockFetch(response(500, "Internal Server Error", "text/plain"));

    const error = await apiRequest("/api/prediction").catch((e) => e);

    expect(error.status).toBe(500);
    expect(error.message).toBe("The request failed (status 500).");
  });

  it("reports an unreachable server", async () => {
    mockFetch(new TypeError("Failed to fetch"));

    const error = await apiRequest("/api/prediction").catch((e) => e);

    expect(error).toBeInstanceOf(ApiError);
    expect(error.status).toBe(0);
    expect(error.message).toBe("Could not reach the server. Please try again.");
  });
});
