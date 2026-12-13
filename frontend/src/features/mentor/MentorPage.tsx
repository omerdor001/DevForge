import { useQuery } from '@tanstack/react-query'
import {
  ArrowLeftIcon,
  BotIcon,
  LoaderCircleIcon,
  MessageSquarePlusIcon,
  SendIcon,
  Trash2Icon,
  XIcon,
} from 'lucide-react'
import { useEffect, useId, useRef, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router'

import { ApiError } from '@/api/client'
import { ideaApi, queryKeys } from '@/api/endpoints'
import type { MentorMessage, RoadmapTask } from '@/api/types'
import { ConfirmDialog } from '@/components/common/ConfirmDialog'
import { ErrorState } from '@/components/common/ErrorState'
import { FormAlert } from '@/components/common/FormAlert'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Label } from '@/components/ui/label'
import { Textarea } from '@/components/ui/textarea'
import { useCurrentRoadmap } from '@/features/roadmap/useRoadmap'
import { cn } from '@/lib/utils'

import { Markdown } from './Markdown'
import {
  MAX_QUESTION,
  mentorErrorMessage,
  TASK_ACTIONS,
  useConversations,
  useCreateConversation,
  useDeleteConversation,
  useMessages,
  useSendMessage,
} from './useMentor'

const STARTERS = [
  'Review my architecture: what would you change before I start?',
  'Explain a technology in our stack that I have not used before.',
  'What should I build first, and why?',
]

function Bubble({
  message,
  pending = false,
}: {
  message: Pick<MentorMessage, 'role' | 'content' | 'truncated'>
  pending?: boolean
}) {
  const mine = message.role === 'USER'
  return (
    <li className={cn('flex', mine ? 'justify-end' : 'justify-start')}>
      <div
        className={cn(
          'max-w-[85%] rounded-xl px-4 py-3',
          mine ? 'bg-primary text-primary-foreground' : 'border bg-card',
          pending && 'opacity-70',
        )}
      >
        <span className="sr-only">{mine ? 'You:' : 'Mentor:'}</span>
        {mine ? (
          <p className="text-sm whitespace-pre-wrap">{message.content}</p>
        ) : (
          <Markdown>{message.content}</Markdown>
        )}
        {message.truncated && (
          <p className="mt-2 text-xs text-muted-foreground">
            This answer was cut off. Ask the mentor to continue.
          </p>
        )}
      </div>
    </li>
  )
}

function Conversation({
  ideaId,
  conversationId,
  focusTask,
  initialDraft,
  onClearFocus,
  ensureConversation,
}: {
  ideaId: string
  conversationId: string | null
  focusTask: RoadmapTask | null
  initialDraft: string
  onClearFocus: (conversationId?: string) => void
  ensureConversation: () => Promise<string>
}) {
  const id = useId()
  const messages = useMessages(conversationId)
  const send = useSendMessage(ideaId)
  const [draft, setDraft] = useState(initialDraft)
  const [pending, setPending] = useState<string | null>(null)
  const endRef = useRef<HTMLDivElement>(null)

  const ordered = [...(messages.data?.pages ?? [])].reverse().flatMap((p) => p.items)
  const count = ordered.length
  useEffect(() => {
    endRef.current?.scrollIntoView?.({ block: 'end' })
  }, [count, pending])

  const submit = async (text: string) => {
    const content = text.trim()
    if (!content || send.isPending) return
    setPending(content)
    setDraft('')
    try {
      const target = conversationId ?? (await ensureConversation())
      await send.mutateAsync({ conversationId: target, content, taskId: focusTask?.id })
      onClearFocus(target)
    } catch {
      // Keep the question so it can be sent again.
      setDraft(content)
    } finally {
      setPending(null)
    }
  }

  return (
    <div className="flex min-h-[60svh] flex-col gap-4">
      <div className="flex-1">
        {messages.isError ? (
          <ErrorState message={messages.error.message} onRetry={() => void messages.refetch()} />
        ) : (
          <>
            {messages.hasNextPage && (
              <div className="mb-3 flex justify-center">
                <Button
                  variant="ghost"
                  size="sm"
                  disabled={messages.isFetchingNextPage}
                  onClick={() => void messages.fetchNextPage()}
                >
                  Load earlier messages
                </Button>
              </div>
            )}
            {count === 0 && !pending && (
              <div className="grid gap-3 rounded-xl border border-dashed p-6 text-sm">
                <p className="font-medium">Ask your project mentor</p>
                <p className="text-muted-foreground">
                  The mentor knows this project, its stack and your roadmap. It explains, reviews
                  and breaks work down rather than writing your project for you.
                </p>
                <div className="flex flex-wrap gap-2">
                  {STARTERS.map((s) => (
                    <button
                      key={s}
                      type="button"
                      onClick={() => setDraft(s)}
                      className="rounded-full border px-3 py-1 text-left hover:bg-accent focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none"
                    >
                      {s}
                    </button>
                  ))}
                </div>
              </div>
            )}
            <ol className="grid gap-3" aria-label="Messages">
              {ordered.map((m) => (
                <Bubble key={m.id} message={m} />
              ))}
              {pending && (
                <Bubble message={{ role: 'USER', content: pending, truncated: false }} pending />
              )}
            </ol>
            {pending && (
              <p
                role="status"
                aria-live="polite"
                className="mt-3 flex items-center gap-2 text-sm text-muted-foreground"
              >
                <LoaderCircleIcon className="size-4 animate-spin" aria-hidden="true" />
                The mentor is thinking…
              </p>
            )}
            <div ref={endRef} />
          </>
        )}
      </div>

      <form
        className="sticky bottom-0 grid gap-2 rounded-xl border bg-background p-3"
        onSubmit={(event) => {
          event.preventDefault()
          void submit(draft)
        }}
      >
        {send.isError && !send.isPending && <FormAlert>{mentorErrorMessage(send.error)}</FormAlert>}
        {focusTask && (
          <div className="flex items-center justify-between gap-2 rounded-md bg-accent/60 px-3 py-1.5 text-sm">
            <span>
              About task: <span className="font-medium">{focusTask.title}</span>
            </span>
            <Button
              type="button"
              variant="ghost"
              size="icon"
              className="size-6"
              aria-label="Stop asking about this task"
              onClick={() => onClearFocus()}
            >
              <XIcon />
            </Button>
          </div>
        )}
        <Label htmlFor={`${id}-question`} className="sr-only">
          Your question
        </Label>
        <Textarea
          id={`${id}-question`}
          rows={3}
          maxLength={MAX_QUESTION}
          placeholder="Ask about your project… (Ctrl+Enter to send)"
          value={draft}
          onChange={(event) => setDraft(event.target.value)}
          onKeyDown={(event) => {
            if (event.key === 'Enter' && (event.ctrlKey || event.metaKey)) {
              event.preventDefault()
              void submit(draft)
            }
          }}
        />
        <div className="flex items-center justify-between gap-2">
          <span className="text-xs text-muted-foreground">
            {draft.length.toLocaleString()} / {MAX_QUESTION.toLocaleString()}
          </span>
          <Button type="submit" disabled={!draft.trim() || send.isPending}>
            <SendIcon /> Send
          </Button>
        </div>
      </form>
    </div>
  )
}

/** `/ideas/:ideaId/mentor`: project-aware mentor conversations. */
export function MentorPage() {
  const { ideaId = '' } = useParams()
  const [params, setParams] = useSearchParams()
  const idea = useQuery({
    queryKey: queryKeys.idea(ideaId),
    queryFn: ({ signal }) => ideaApi.get(ideaId, signal),
  })
  const conversations = useConversations(ideaId)
  const roadmap = useCurrentRoadmap(ideaId)
  const create = useCreateConversation(ideaId)
  const remove = useDeleteConversation(ideaId)
  const [confirmDelete, setConfirmDelete] = useState<string | null>(null)

  const selectedParam = params.get('c')
  const list = conversations.data ?? []
  const selected = list.find((c) => c.id === selectedParam)?.id ?? list[0]?.id ?? null
  const taskId = params.get('task')
  const focusTask =
    roadmap.data?.phases.flatMap((p) => p.tasks).find((t) => t.id === taskId) ?? null
  const action = params.get('action')
  const initialDraft = focusTask && action ? (TASK_ACTIONS[action] ?? '') : ''

  const select = (conversationId: string | null) =>
    setParams((current) => {
      const next = new URLSearchParams(current)
      if (conversationId) next.set('c', conversationId)
      else next.delete('c')
      return next
    })
  // react-router hands functional updates the params of the last render, so only touch the URL
  // when there is a focus to clear, and carry the conversation the question went to: it may have
  // been created (and selected) a moment ago, after that render.
  const clearFocus = (conversationId?: string) =>
    (taskId || action) &&
    setParams((current) => {
      const next = new URLSearchParams(current)
      next.delete('task')
      next.delete('action')
      if (conversationId) next.set('c', conversationId)
      return next
    })

  const title = idea.data?.summary.title
  if (idea.isError) {
    const notFound = idea.error instanceof ApiError && idea.error.status === 404
    return (
      <div className="flex min-h-[50svh] items-center justify-center">
        <ErrorState
          title={notFound ? 'Idea not found' : "Couldn't load the mentor"}
          message={
            notFound
              ? 'It may have been deleted, or it belongs to another account.'
              : idea.error.message
          }
        />
      </div>
    )
  }

  return (
    <div className="grid gap-6">
      <header className="grid gap-3">
        <Link
          to={`/ideas/${ideaId}`}
          className="inline-flex w-fit items-center gap-1 text-sm text-muted-foreground hover:text-foreground"
        >
          <ArrowLeftIcon className="size-4" aria-hidden="true" /> Back to the idea
        </Link>
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h1 className="flex items-center gap-2 text-2xl font-semibold tracking-tight">
            <BotIcon className="size-6 text-primary" aria-hidden="true" />
            Mentor{title ? `: ${title}` : ''}
          </h1>
          {roadmap.data && (
            <Link to={`/ideas/${ideaId}/roadmap`} className="text-sm text-primary hover:underline">
              Roadmap · {roadmap.data.progress.percent}% complete
            </Link>
          )}
        </div>
      </header>

      <div className="grid gap-6 lg:grid-cols-[16rem_1fr]">
        <aside aria-label="Conversations" className="grid content-start gap-2">
          <Button
            variant="outline"
            disabled={create.isPending}
            onClick={() => create.mutate(undefined, { onSuccess: (c) => select(c.id) })}
          >
            <MessageSquarePlusIcon /> New conversation
          </Button>
          {conversations.isPending ? (
            <Card className="h-24 animate-pulse" aria-busy="true" />
          ) : (
            <ul className="grid gap-1">
              {list.map((c) => (
                <li key={c.id} className="group flex items-center gap-1">
                  <button
                    type="button"
                    aria-current={c.id === selected ? 'true' : undefined}
                    onClick={() => select(c.id)}
                    className={cn(
                      'min-w-0 flex-1 truncate rounded-md px-3 py-2 text-left text-sm hover:bg-accent focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none',
                      c.id === selected && 'bg-accent font-medium',
                    )}
                  >
                    {c.title ?? 'New conversation'}
                  </button>
                  <Button
                    variant="ghost"
                    size="icon"
                    className="size-8 opacity-60 group-hover:opacity-100"
                    aria-label={`Delete conversation ${c.title ?? 'New conversation'}`}
                    onClick={() => setConfirmDelete(c.id)}
                  >
                    <Trash2Icon />
                  </Button>
                </li>
              ))}
            </ul>
          )}
        </aside>

        <Conversation
          key={`${focusTask?.id ?? ''}-${action ?? ''}`}
          ideaId={ideaId}
          conversationId={selected}
          focusTask={focusTask}
          initialDraft={initialDraft}
          onClearFocus={clearFocus}
          ensureConversation={async () => {
            const created = await create.mutateAsync()
            select(created.id)
            return created.id
          }}
        />
      </div>

      <ConfirmDialog
        open={confirmDelete !== null}
        onOpenChange={(open) => !open && setConfirmDelete(null)}
        title="Delete this conversation?"
        description="Its messages are deleted permanently."
        confirmLabel="Delete"
        pending={remove.isPending}
        onConfirm={() =>
          confirmDelete &&
          remove.mutate(confirmDelete, {
            onSuccess: () => {
              setConfirmDelete(null)
              if (confirmDelete === selected) select(null)
            },
          })
        }
      />
    </div>
  )
}
