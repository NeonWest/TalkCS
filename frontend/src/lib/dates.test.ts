import { describe, it, expect } from 'vitest';
import { toLocalDateString, shiftMonth } from './dates';

describe('toLocalDateString', () => {
    it('uses the local date parts', () => {
        expect(toLocalDateString(new Date(2026, 0, 5))).toBe('2026-01-05');
    });

    it('keeps the local day just after local midnight', () => {
        // East of UTC, toISOString() would give the previous day here.
        expect(toLocalDateString(new Date(2026, 11, 31, 0, 30))).toBe('2026-12-31');
    });

    it('keeps the local day just before local midnight', () => {
        // West of UTC, toISOString() would give the next day here.
        expect(toLocalDateString(new Date(2026, 1, 28, 23, 59))).toBe('2026-02-28');
    });
});

describe('shiftMonth', () => {
    it('goes from Jan 31 to February, not March', () => {
        const next = shiftMonth(new Date(2026, 0, 31), 1);
        expect(next.getFullYear()).toBe(2026);
        expect(next.getMonth()).toBe(1);
    });

    it('goes from Mar 31 back to February, not March again', () => {
        const prev = shiftMonth(new Date(2026, 2, 31), -1);
        expect(prev.getMonth()).toBe(1);
    });

    it('crosses year boundaries', () => {
        const next = shiftMonth(new Date(2026, 11, 30), 1);
        expect(next.getFullYear()).toBe(2027);
        expect(next.getMonth()).toBe(0);
        const prev = shiftMonth(new Date(2026, 0, 29), -1);
        expect(prev.getFullYear()).toBe(2025);
        expect(prev.getMonth()).toBe(11);
    });

    it('does not mutate the input', () => {
        const d = new Date(2026, 0, 31);
        shiftMonth(d, 1);
        expect(d.getDate()).toBe(31);
    });
});
