import { apiRequest } from "./apiClient";

// Energy and symptom patterns by cycle day, found by the backend
export function getPatterns() {
  return apiRequest("/api/patterns");
}
