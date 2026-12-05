const FORMAT = new Intl.DateTimeFormat(undefined, {
  month: 'short',
  day: 'numeric',
  year: 'numeric',
})

/** Formats an ISO date (`2026-12-31`) from the schedule as a calendar date, with no time zone shift. */
export function formatEstimate(isoDate: string): string {
  const [year = 1970, month = 1, day = 1] = isoDate.split('-').map(Number)
  return FORMAT.format(new Date(year, month - 1, day))
}
