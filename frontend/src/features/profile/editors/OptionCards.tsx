import { Label } from '@/components/ui/label'
import { RadioGroup, RadioGroupItem } from '@/components/ui/radio-group'
import { cn } from '@/lib/utils'

export interface CardOption<T extends string> {
  value: T
  label: string
  description?: string | null
}

/** Single choice rendered as selectable cards (a radio group underneath). */
export function OptionCards<T extends string>({
  name,
  label,
  options,
  value,
  onChange,
  columns = 2,
}: {
  name: string
  label: string
  options: CardOption<T>[]
  value: T | null
  onChange: (value: T) => void
  columns?: 2 | 3
}) {
  return (
    <RadioGroup
      aria-label={label}
      value={value ?? ''}
      onValueChange={(v) => onChange(v as T)}
      className={cn('grid gap-3', columns === 3 ? 'sm:grid-cols-3' : 'sm:grid-cols-2')}
    >
      {options.map((option) => {
        const id = `${name}-${option.value}`
        const checked = option.value === value
        return (
          <Label
            key={option.value}
            htmlFor={id}
            className={cn(
              'flex cursor-pointer items-start gap-3 rounded-lg border p-4 font-normal transition-colors hover:bg-accent/50',
              checked && 'border-primary bg-accent/60',
            )}
          >
            <RadioGroupItem id={id} value={option.value} className="mt-0.5" />
            <span className="grid gap-1">
              <span className="font-medium">{option.label}</span>
              {option.description && (
                <span className="text-sm text-muted-foreground">{option.description}</span>
              )}
            </span>
          </Label>
        )
      })}
    </RadioGroup>
  )
}
