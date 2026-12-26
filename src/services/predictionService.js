import { apiRequest } from "./apiClient";

export function getPrediction() {
  return apiRequest("/api/prediction");
}
