import { describe, expect, it } from 'vitest'

import { safeRedirect } from './guards'

describe('safeRedirect', () => {
  it('keeps in-app paths', () => {
    expect(safeRedirect('/settings?tab=account')).toBe('/settings?tab=account')
  })

  it.each([undefined, null, 42, '', 'https://evil.example', '//evil.example/path', 'settings'])(
    'falls back to the dashboard for %s',
    (value) => {
      expect(safeRedirect(value)).toBe('/dashboard')
    },
  )
})
