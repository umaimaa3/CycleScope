// Shared helper for calls to the CycleScope backend.
//
// Every request goes through apiRequest, which checks the response and throws
// an ApiError carrying the backend's ProblemDetail "detail" message when a
// request fails. Milestone 8 extends it to send the demo session header.

// Hardcoded for local development; configurable in Milestone 9
export const API_BASE_URL = "http://localhost:8080";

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

// Sends a request to the backend and returns the parsed JSON body,
// or null when the response has no body
export async function apiRequest(path, { method = "GET", body } = {}) {
  const options = { method };

  if (body !== undefined) {
    options.headers = { "Content-Type": "application/json" };
    options.body = JSON.stringify(body);
  }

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
