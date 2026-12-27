import { apiRequest } from "./apiClient";

// Per-day cycle information for each date from "from" to "to", inclusive
// ("YYYY-MM-DD"; at most 42 days)
export function getCalendarDays(from, to) {
  return apiRequest(`/api/calendar-days?from=${from}&to=${to}`);
}
