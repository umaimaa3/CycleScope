import { apiRequest } from "./apiClient";

const PATH = "/api/cycle";

export function getCycleData() {
  return apiRequest(PATH);
}

export function saveCycleData(cycleData) {
  return apiRequest(PATH, { method: "POST", body: cycleData });
}
