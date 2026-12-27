// Formats a Date as "YYYY-MM-DD" using the browser's local date,
// the format the backend uses for dates
export function toIsoDate(date) {
    const year = date.getFullYear();
    const month = String(date.getMonth() + 1).padStart(2, "0");
    const day = String(date.getDate()).padStart(2, "0");

    return `${year}-${month}-${day}`;
}

// Parses a backend "YYYY-MM-DD" date as a local Date at midnight
export function parseIsoDate(isoDate) {
    const [year, month, day] = isoDate.split("-").map(Number);
    return new Date(year, month - 1, day);
}

// Returns a new Date the given number of days later (or earlier when negative)
export function addDays(date, days) {
    return new Date(date.getFullYear(), date.getMonth(), date.getDate() + days);
}

// Formats a backend "YYYY-MM-DD" date as MM/DD/YYYY
export function formatDate(isoDate) {
    const [year, month, day] = isoDate.split("-");
    return `${month}/${day}/${year}`;
}
