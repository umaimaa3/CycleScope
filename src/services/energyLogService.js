import { apiRequest } from "./apiClient";

const PATH = "/api/energy-logs";

export function getEnergyLogs() {
  return apiRequest(PATH);
}

// Saves the date's rating, replacing an existing one
export function saveEnergyLog(logDate, rating) {
  return apiRequest(`${PATH}/${logDate}`, { method: "PUT", body: { rating } });
}

export async function deleteEnergyLog(logDate) {
  await apiRequest(`${PATH}/${logDate}`, { method: "DELETE" });
}
