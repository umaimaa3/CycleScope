import { apiRequest } from "./apiClient";

const PATH = "/api/cycle-history";

// Returns all logged cycles, completed and active
export function getAllCycles() {
  return apiRequest(PATH);
}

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

// Undoes the latest period start: deletes the active cycle and reopens the previous one
export function undoLatestPeriodStart(cycleId) {
  return apiRequest(`${PATH}/${cycleId}`, { method: "DELETE" });
}

// Removes the active cycle's period end
export function clearPeriodEnd(cycleId) {
  return apiRequest(`${PATH}/${cycleId}/end`, { method: "DELETE" });
}
