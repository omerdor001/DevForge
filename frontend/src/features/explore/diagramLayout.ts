import type { ArchitectureComponent, ComponentType } from '@/api/types'

/** Left-to-right columns: callers on the left, state and external systems on the right. */
const COLUMN: Record<ComponentType, number> = {
  CLIENT: 0,
  GATEWAY: 1,
  SERVICE: 2,
  WORKER: 2,
  CACHE: 3,
  QUEUE: 3,
  DATABASE: 4,
  STORAGE: 4,
  EXTERNAL: 4,
}

export const NODE_W = 150
export const NODE_H = 46
const COL_GAP = 80
const ROW_GAP = 22
const PAD = 16

export interface Placed {
  component: ArchitectureComponent
  x: number
  y: number
}

/** Positions nodes in type columns; only non-empty columns take space. Exported for tests. */
export function layout(components: ArchitectureComponent[]) {
  const used = [...new Set(components.map((c) => COLUMN[c.type]))].sort((a, b) => a - b)
  const rows = new Map<number, number>()
  const placed = new Map<string, Placed>()
  for (const component of components) {
    const column = used.indexOf(COLUMN[component.type])
    const row = rows.get(column) ?? 0
    rows.set(column, row + 1)
    placed.set(component.key.toUpperCase(), {
      component,
      x: PAD + column * (NODE_W + COL_GAP),
      y: PAD + row * (NODE_H + ROW_GAP),
    })
  }
  const maxRows = Math.max(1, ...rows.values())
  return {
    placed,
    width: PAD * 2 + used.length * NODE_W + Math.max(0, used.length - 1) * COL_GAP,
    height: PAD * 2 + maxRows * NODE_H + (maxRows - 1) * ROW_GAP,
  }
}
