/**
 * Formats a Date as YYYY-MM-DD using the local calendar date.
 * Unlike `toISOString()`, this does not shift the day for users outside UTC.
 */
export function toLocalDateString(date: Date): string {
    const y = date.getFullYear();
    const m = String(date.getMonth() + 1).padStart(2, '0');
    const d = String(date.getDate()).padStart(2, '0');
    return `${y}-${m}-${d}`;
}

/**
 * Returns a new Date moved by `delta` months, pinned to the 1st of the month so
 * that e.g. Jan 31 + 1 month gives February rather than overflowing into March.
 */
export function shiftMonth(date: Date, delta: number): Date {
    const next = new Date(date);
    next.setDate(1);
    next.setMonth(next.getMonth() + delta);
    return next;
}
