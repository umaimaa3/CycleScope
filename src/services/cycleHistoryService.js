import { apiRequest } from "./apiClient";

const PATH = "/api/cycle-history";

// Returns the active cycle, or null when no cycle has been logged
export async function getCurrentCycle() {
  try {
    return await apiRequest(`${PATH}/current`);
  } catch (error) {
    if (error.status === 404) {
      return null;
    }
    throw error;
  }
}

// Logs a period start; uncertain marks "not sure about this date"
export function recordPeriodStart(actualStartDate, uncertain = false) {
  return apiRequest(`${PATH}/start`, {
    method: "POST",
    body: { actualStartDate, uncertain },
  });
}

export function recordPeriodEnd(cycleId, actualEndDate) {
  return apiRequest(`${PATH}/${cycleId}/end`, {
    method: "POST",
    body: { actualEndDate },
  });
}

// Records the Ghost prompt's "still late" answer
export function recordStillLate(cycleId) {
  return apiRequest(`${PATH}/${cycleId}/still-late`, { method: "POST" });
}
