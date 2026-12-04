/** Comma-separated technologies per field; empty fields are ignored. */
export function parseStacks(fields: string[]): string[][] {
  return fields
    .map((f) =>
      f
        .split(',')
        .map((t) => t.trim())
        .filter(Boolean),
    )
    .filter((stack) => stack.length > 0)
}
