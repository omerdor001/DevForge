import type * as React from 'react'

import type { ArchitectureResult, ComponentType, ExploreOptions } from '@/api/types'
import { Tabs, TabsContent, TabsList, TabsTrigger } from '@/components/ui/tabs'

import { ArchitectureDiagram } from './ArchitectureDiagram'

function Block({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <section className="grid gap-2">
      <h3 className="font-semibold">{title}</h3>
      {children}
    </section>
  )
}

function List({ items, ordered = false }: { items: string[]; ordered?: boolean }) {
  const Tag = ordered ? 'ol' : 'ul'
  return (
    <Tag className={`${ordered ? 'list-decimal' : 'list-disc'} grid gap-1 pl-5 text-sm`}>
      {items.map((item, i) => (
        <li key={`${i}-${item}`}>{item}</li>
      ))}
    </Tag>
  )
}

/** Junior, Mid-level and Senior designs of the same project, one tab each. */
export function ArchitectureView({
  architecture,
  options,
}: {
  architecture: ArchitectureResult
  options: ExploreOptions | undefined
}) {
  const label = (list: 'architectureLevels' | 'componentTypes' | 'complexities', value: string) =>
    options?.[list].find((o) => o.value === value)?.label ?? value
  const first = architecture.levels[0]?.level ?? 'JUNIOR'

  return (
    <Tabs defaultValue={first} className="grid gap-4">
      <TabsList aria-label="Architecture level" className="w-fit">
        {architecture.levels.map((level) => (
          <TabsTrigger key={level.level} value={level.level}>
            {label('architectureLevels', level.level)}
          </TabsTrigger>
        ))}
      </TabsList>
      {architecture.levels.map((level) => (
        <TabsContent key={level.level} value={level.level} className="grid gap-6">
          <header className="grid gap-2">
            <div className="flex flex-wrap items-center gap-2">
              <h2 className="text-xl font-semibold">{level.title}</h2>
              <span className="rounded-full border px-2.5 py-0.5 text-xs">
                Complexity: {label('complexities', level.complexity)}
              </span>
            </div>
            <p className="text-sm">{level.overview}</p>
          </header>
          <ArchitectureDiagram
            title={`${label('architectureLevels', level.level)} architecture: ${level.title}`}
            components={level.components}
            connections={level.connections}
            typeLabel={(type: ComponentType) => label('componentTypes', type)}
          />
          <div className="grid gap-6 lg:grid-cols-2">
            <Block title="Components">
              <ul className="grid gap-1.5 text-sm">
                {level.components.map((c) => (
                  <li key={c.key}>
                    <span className="font-medium">{c.name}</span>{' '}
                    <span className="text-muted-foreground">
                      ({label('componentTypes', c.type)}): {c.responsibility}
                    </span>
                  </li>
                ))}
              </ul>
            </Block>
            <Block title="Technology choices">
              <ul className="grid gap-1.5 text-sm">
                {level.technologies.map((t) => (
                  <li key={t.name}>
                    <span className="font-medium">{t.name}</span>:{' '}
                    <span className="text-muted-foreground">{t.purpose}</span>
                  </li>
                ))}
              </ul>
            </Block>
            <Block title="Data flow">
              <List items={level.dataFlow} ordered />
            </Block>
            <Block title="Trade-offs">
              <List items={level.tradeoffs} />
            </Block>
            <Block title="Complexity">
              <p className="text-sm">{level.complexityNotes}</p>
            </Block>
            <Block title="Operations">
              <List items={level.operations} />
            </Block>
          </div>
          <Block title="When this architecture fits">
            <p className="text-sm">{level.whenAppropriate}</p>
          </Block>
        </TabsContent>
      ))}
    </Tabs>
  )
}
