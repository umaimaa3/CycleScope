import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { API_BASE_URL, ApiError, SESSION_STORAGE_KEY, apiRequest } from "./apiClient";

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

beforeEach(() => {
  vi.spyOn(Intl.DateTimeFormat.prototype, "resolvedOptions")
    .mockReturnValue({ timeZone: "Asia/Tokyo" });
});

afterEach(() => {
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("apiRequest", () => {
  // These tests start with a session, so each makes a single request
  beforeEach(() => {
    sessionStorage.setItem(SESSION_STORAGE_KEY, "stored-token");
  });

  it("sends a GET request to the backend and returns the JSON body", async () => {
    const fetchMock = mockFetch(response(200, { phase: "Luteal" }));

    await expect(apiRequest("/api/prediction")).resolves.toEqual({ phase: "Luteal" });

    expect(fetchMock).toHaveBeenCalledWith(`${API_BASE_URL}/api/prediction`, {
      method: "GET",
      headers: { "X-Demo-Session": "stored-token", "X-Time-Zone": "Asia/Tokyo" },
    });
  });

  it("sends a JSON body with its content type", async () => {
    const fetchMock = mockFetch(response(200, { id: 1 }));

    await apiRequest("/api/cycle-history/start", {
      method: "POST",
      body: { actualStartDate: "2026-12-25" },
    });

    expect(fetchMock).toHaveBeenCalledWith(`${API_BASE_URL}/api/cycle-history/start`, {
      method: "POST",
      headers: { "X-Demo-Session": "stored-token", "X-Time-Zone": "Asia/Tokyo", "Content-Type": "application/json" },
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

describe("demo session", () => {
  const SESSION_URL = `${API_BASE_URL}/api/demo-sessions`;

  // Answers session creation with new-token-1, new-token-2, ... and every
  // other request with an empty object
  function mockBackend() {
    let created = 0;
    const fetchMock = vi.fn(async (url) =>
      url === SESSION_URL
        ? response(201, { token: `new-token-${++created}` })
        : response(200, {})
    );
    vi.stubGlobal("fetch", fetchMock);
    return fetchMock;
  }

  function callsTo(fetchMock, url) {
    return fetchMock.mock.calls.filter(([calledUrl]) => calledUrl === url);
  }

  it("creates and stores a session before the first request", async () => {
    const fetchMock = mockBackend();

    await apiRequest("/api/prediction");

    expect(fetchMock.mock.calls).toEqual([
      [SESSION_URL, { method: "POST", headers: { "X-Time-Zone": "Asia/Tokyo" } }],
      [`${API_BASE_URL}/api/prediction`, {
        method: "GET",
        headers: { "X-Demo-Session": "new-token-1", "X-Time-Zone": "Asia/Tokyo" },
      }],
    ]);
    expect(sessionStorage.getItem(SESSION_STORAGE_KEY)).toBe("new-token-1");
  });

  it("reuses the stored session for later requests", async () => {
    const fetchMock = mockBackend();

    await apiRequest("/api/prediction");
    await apiRequest("/api/symptoms");

    expect(callsTo(fetchMock, SESSION_URL)).toHaveLength(1);
  });

  it("creates only one session for simultaneous first requests", async () => {
    const fetchMock = mockBackend();

    await Promise.all([apiRequest("/api/prediction"), apiRequest("/api/symptoms")]);

    expect(callsTo(fetchMock, SESSION_URL)).toHaveLength(1);
    for (const path of ["/api/prediction", "/api/symptoms"]) {
      const [[, options]] = callsTo(fetchMock, `${API_BASE_URL}${path}`);
      expect(options.headers["X-Demo-Session"]).toBe("new-token-1");
    }
  });

  it("reports a failed creation and tries again on the next request", async () => {
    mockFetch(new TypeError("Failed to fetch"));

    const error = await apiRequest("/api/prediction").catch((e) => e);
    expect(error.message).toBe("Could not reach the server. Please try again.");
    expect(sessionStorage.getItem(SESSION_STORAGE_KEY)).toBeNull();

    mockBackend();
    await expect(apiRequest("/api/prediction")).resolves.toEqual({});
  });
});
