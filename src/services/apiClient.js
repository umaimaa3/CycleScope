// Shared helper for calls to the CycleScope backend.
//
// Every request goes through apiRequest, which checks the response and throws
// an ApiError carrying the backend's ProblemDetail "detail" message when a
// request fails. It also creates the tab's demo session when there is none yet,
// and sends its token with every request.

// Hardcoded for local development; configurable in Milestone 9
export const API_BASE_URL = "http://localhost:8080";

// Each browser tab has its own demo session. The token is not a login: it
// only keeps visitors' fictional data apart
export const SESSION_STORAGE_KEY = "cyclescope.demoSession";
const SESSION_HEADER = "X-Demo-Session";
const TIME_ZONE_HEADER = "X-Time-Zone";

const NETWORK_ERROR_MESSAGE = "Could not reach the server. Please try again.";

export class ApiError extends Error {
  constructor(message, status) {
    super(message);
    this.name = "ApiError";
    // HTTP status, or 0 when the server could not be reached
    this.status = status;
  }
}

// Reads the ProblemDetail "detail" message from an error response, if any
async function readErrorDetail(response) {
  try {
    const problem = await response.json();
    return typeof problem?.detail === "string" && problem.detail ? problem.detail : null;
  } catch {
    return null;
  }
}

// The backend works out "today" in this time zone (an IANA name such as
// "America/Toronto"). Read for each request, so it follows a visitor who travels
function timeZoneHeader() {
  const { timeZone } = Intl.DateTimeFormat().resolvedOptions();
  return timeZone ? { [TIME_ZONE_HEADER]: timeZone } : {};
}

// Sends one request and returns the parsed JSON body, or null when the
// response has no body
async function send(path, options) {
  let response;

  try {
    response = await fetch(`${API_BASE_URL}${path}`, options);
  } catch {
    throw new ApiError(NETWORK_ERROR_MESSAGE, 0);
  }

  if (!response.ok) {
    const detail = await readErrorDetail(response);
    throw new ApiError(
      detail ?? `The request failed (status ${response.status}).`,
      response.status
    );
  }

  const text = await response.text();

  return text ? JSON.parse(text) : null;
}

// The session creation in progress, if any. Pages send several requests at
// once, and they must all wait for the same session
let pendingSession = null;

async function createSession() {
  const { token } = await send("/api/demo-sessions", {
    method: "POST",
    headers: timeZoneHeader(),
  });
  sessionStorage.setItem(SESSION_STORAGE_KEY, token);
  return token;
}

// Returns this tab's session token, creating a session on first use
// A failed creation is not remembered, so the next request tries again
async function getSessionToken() {
  const storedToken = sessionStorage.getItem(SESSION_STORAGE_KEY);

  if (storedToken) {
    return storedToken;
  }

  pendingSession ??= createSession().finally(() => {
    pendingSession = null;
  });

  return pendingSession;
}

// Sends a request to the backend in this tab's demo session and returns the
// parsed JSON body, or null when the response has no body
export async function apiRequest(path, { method = "GET", body } = {}) {
  const options = {
    method,
    headers: { [SESSION_HEADER]: await getSessionToken(), ...timeZoneHeader() },
  };

  if (body !== undefined) {
    options.headers["Content-Type"] = "application/json";
    options.body = JSON.stringify(body);
  }

  return send(path, options);
}
