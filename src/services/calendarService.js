import { apiRequest } from "./apiClient";

const PATH = "/api/calendar-events";

export function getCalendarEvents() {
  return apiRequest(PATH);
}

export function addCalendarEvent(eventDate, eventText) {
  return apiRequest(PATH, { method: "POST", body: { eventDate, eventText } });
}

export function updateCalendarEvent(id, eventText) {
  return apiRequest(`${PATH}/${id}`, { method: "PUT", body: { eventText } });
}

export async function deleteCalendarEvent(id) {
  await apiRequest(`${PATH}/${id}`, { method: "DELETE" });
}
