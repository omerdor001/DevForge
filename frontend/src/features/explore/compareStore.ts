import { useSyncExternalStore } from 'react'

/** The ideas picked for comparison; kept in localStorage so the tray survives navigation. */
export interface CompareItem {
  id: string
  title: string
}

export const MAX_COMPARE = 3
const STORAGE_KEY = 'devforge.compare'

type Listener = () => void
const listeners = new Set<Listener>()
let cached: CompareItem[] | null = null

function read(): CompareItem[] {
  if (cached) return cached
  try {
    const parsed: unknown = JSON.parse(localStorage.getItem(STORAGE_KEY) ?? '[]')
    cached = Array.isArray(parsed)
      ? parsed
          .filter(
            (i): i is CompareItem =>
              typeof i === 'object' &&
              i !== null &&
              typeof (i as CompareItem).id === 'string' &&
              typeof (i as CompareItem).title === 'string',
          )
          .slice(0, MAX_COMPARE)
      : []
  } catch {
    cached = []
  }
  return cached
}

function write(items: CompareItem[]) {
  cached = items
  localStorage.setItem(STORAGE_KEY, JSON.stringify(items))
  listeners.forEach((listener) => listener())
}

export const compareTray = {
  items: read,
  has: (id: string) => read().some((i) => i.id === id),
  /** Adds the idea unless the tray is full; returns whether it is now in the tray. */
  add(item: CompareItem): boolean {
    const items = read()
    if (items.some((i) => i.id === item.id)) return true
    if (items.length >= MAX_COMPARE) return false
    write([...items, item])
    return true
  },
  remove(id: string) {
    write(read().filter((i) => i.id !== id))
  },
  clear() {
    write([])
  },
  subscribe(listener: Listener) {
    listeners.add(listener)
    return () => listeners.delete(listener)
  },
  /** Test helper: forget the cached state after localStorage was cleared. */
  reset() {
    cached = null
    listeners.forEach((listener) => listener())
  },
}

export function useCompareTray(): CompareItem[] {
  return useSyncExternalStore(compareTray.subscribe, compareTray.items, compareTray.items)
}
