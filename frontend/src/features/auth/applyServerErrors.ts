import type { FieldValues, Path, UseFormSetError } from 'react-hook-form'

import { ApiError } from '@/api/client'

/**
 * Maps server-side field errors onto form fields. Returns a form-level message for anything that
 * cannot be attached to a field.
 */
export function applyServerErrors<T extends FieldValues>(
  error: unknown,
  fields: readonly Path<T>[],
  setError: UseFormSetError<T>,
): string | null {
  if (!(error instanceof ApiError)) return 'Something went wrong. Please try again.'
  if (error.code === 'RATE_LIMITED') {
    const wait = error.retryAfterSeconds ? ` in ${error.retryAfterSeconds} seconds` : ' later'
    return `Too many attempts. Please try again${wait}.`
  }
  let unmatched = error.fieldErrors.length === 0
  for (const fieldError of error.fieldErrors) {
    const field = fields.find((f) => f === fieldError.field)
    if (field) {
      setError(field, { type: 'server', message: capitalize(fieldError.message) })
    } else {
      unmatched = true
    }
  }
  return unmatched ? error.message : null
}

function capitalize(text: string): string {
  return text.charAt(0).toUpperCase() + text.slice(1)
}
