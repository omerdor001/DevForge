import { useId } from 'react'

import type { ArchitectureComponent, ArchitectureConnection, ComponentType } from '@/api/types'

import { layout, NODE_H, NODE_W, type Placed } from './diagramLayout'

function truncate(text: string, max: number) {
  return text.length > max ? `${text.slice(0, max - 1)}…` : text
}

/**
 * Component diagram drawn from the structured nodes and edges the AI returned (never from
 * AI-generated SVG). A text list of the connections follows for screen readers.
 */
export function ArchitectureDiagram({
  title,
  components,
  connections,
  typeLabel,
}: {
  title: string
  components: ArchitectureComponent[]
  connections: ArchitectureConnection[]
  typeLabel: (type: ComponentType) => string
}) {
  const markerId = useId()
  const { placed, width, height } = layout(components)
  const edges = connections
    .map((c) => ({ c, from: placed.get(c.from.toUpperCase()), to: placed.get(c.to.toUpperCase()) }))
    .filter((e): e is { c: ArchitectureConnection; from: Placed; to: Placed } =>
      Boolean(e.from && e.to),
    )

  return (
    <figure className="grid gap-2">
      <div className="overflow-x-auto rounded-lg border bg-muted/20 p-2">
        <svg
          role="img"
          aria-labelledby={`${markerId}-title`}
          viewBox={`0 0 ${width} ${height}`}
          width={width}
          height={height}
          className="text-muted-foreground"
        >
          <title id={`${markerId}-title`}>{title}</title>
          <defs>
            <marker
              id={markerId}
              viewBox="0 0 10 10"
              refX="9"
              refY="5"
              markerWidth="7"
              markerHeight="7"
              orient="auto-start-reverse"
            >
              <path d="M 0 0 L 10 5 L 0 10 z" fill="currentColor" />
            </marker>
          </defs>
          {edges.map(({ c, from, to }, i) => {
            const forward = to.x >= from.x
            const sameColumn = to.x === from.x
            const x1 = sameColumn ? from.x + NODE_W / 2 : forward ? from.x + NODE_W : from.x
            const y1 = sameColumn ? (to.y > from.y ? from.y + NODE_H : from.y) : from.y + NODE_H / 2
            const x2 = sameColumn ? to.x + NODE_W / 2 : forward ? to.x : to.x + NODE_W
            const y2 = sameColumn ? (to.y > from.y ? to.y : to.y + NODE_H) : to.y + NODE_H / 2
            return (
              <g key={`${c.from}-${c.to}-${i}`}>
                <line
                  x1={x1}
                  y1={y1}
                  x2={x2}
                  y2={y2}
                  stroke="currentColor"
                  strokeWidth={1.5}
                  markerEnd={`url(#${markerId})`}
                />
                <text
                  x={(x1 + x2) / 2}
                  y={(y1 + y2) / 2 - 4}
                  textAnchor="middle"
                  fontSize={10}
                  fill="currentColor"
                  paintOrder="stroke"
                  stroke="var(--background)"
                  strokeWidth={3}
                >
                  {truncate(c.label, 22)}
                </text>
              </g>
            )
          })}
          {[...placed.values()].map(({ component, x, y }) => (
            <g key={component.key}>
              <rect
                x={x}
                y={y}
                width={NODE_W}
                height={NODE_H}
                rx={8}
                fill="var(--card)"
                stroke="var(--border)"
              />
              <text
                x={x + NODE_W / 2}
                y={y + 19}
                textAnchor="middle"
                fontSize={12}
                fontWeight={600}
                fill="var(--foreground)"
              >
                {truncate(component.name, 20)}
              </text>
              <text
                x={x + NODE_W / 2}
                y={y + 35}
                textAnchor="middle"
                fontSize={10}
                fill="currentColor"
              >
                {typeLabel(component.type)}
              </text>
            </g>
          ))}
        </svg>
      </div>
      <figcaption className="sr-only">
        Connections:{' '}
        {edges
          .map(({ c, from, to }) => `${from.component.name} to ${to.component.name} (${c.label})`)
          .join('; ')}
      </figcaption>
    </figure>
  )
}
