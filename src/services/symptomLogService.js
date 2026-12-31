import { apiRequest } from "./apiClient";

const PATH = "/api/symptoms";

export function getSymptomLogs() {
  return apiRequest(PATH);
}

export function addSymptomLog(logDate, symptom, intensity) {
  return apiRequest(PATH, { method: "POST", body: { logDate, symptom, intensity } });
}

export async function deleteSymptomLog(id) {
  await apiRequest(`${PATH}/${id}`, { method: "DELETE" });
}

// The symptoms that can be logged: [{ label, positive }]
export function getSymptomOptions() {
  return apiRequest(`${PATH}/options`);
}
