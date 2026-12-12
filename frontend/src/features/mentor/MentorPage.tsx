import { useQuery } from '@tanstack/react-query'
import {
  ArrowLeftIcon,
  BotIcon,
  LoaderCircleIcon,
  MapIcon,
  MessageSquareIcon,
  MessageSquarePlusIcon,
  SendIcon,
  SparklesIcon,
  Trash2Icon,
  XIcon,
} from 'lucide-react'
import { type RefObject, useEffect, useId, useLayoutEffect, useRef, useState } from 'react'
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

/**
 * Sizes an element to the viewport space below it, so the chat fits on one screen whatever sits
 * above it (the email banner, a wrapped title). The CSS height on the element is the first-paint
 * fallback.
 */
function useFillViewport(ref: RefObject<HTMLElement | null>) {
  useLayoutEffect(() => {
    const el = ref.current
    if (!el || typeof ResizeObserver === 'undefined') return
    const fit = () => {
      const top = el.getBoundingClientRect().top + window.scrollY
      const bottom = parseFloat(getComputedStyle(el.parentElement ?? el).paddingBottom) || 0
      el.style.height = `${Math.max(window.innerHeight - top - bottom, 0)}px`
    }
    fit()
    const observer = new ResizeObserver(fit)
    if (el.parentElement) observer.observe(el.parentElement)
    window.addEventListener('resize', fit)
    return () => {
      observer.disconnect()
      window.removeEventListener('resize', fit)
    }
  }, [ref])
}

const STARTERS = [
  'Review my architecture: what would you change before I start?',
  'Explain a technology in our stack that I have not used before.',
  'What should I build first, and why?',
]

function MentorAvatar() {
  return (
    <span
      aria-hidden="true"
      className="mt-0.5 flex size-8 shrink-0 items-center justify-center rounded-full bg-primary/10 text-primary"
    >
      <BotIcon className="size-4" />
    </span>
  )
}

function Bubble({
  message,
  pending = false,
}: {
  message: Pick<MentorMessage, 'role' | 'content' | 'truncated'>
  pending?: boolean
}) {
  const mine = message.role === 'USER'
  return (
    <li className={cn('flex min-w-0 gap-3', mine ? 'justify-end' : 'justify-start')}>
      {!mine && <MentorAvatar />}
      <div
        className={cn(
          'min-w-0 rounded-2xl px-4 py-3',
          mine
            ? 'max-w-[85%] rounded-br-md bg-primary text-primary-foreground sm:max-w-[75%]'
            : 'flex-1 rounded-tl-md border bg-card shadow-xs',
          pending && 'opacity-70',
        )}
      >
        <span className="sr-only">{mine ? 'You:' : 'Mentor:'}</span>
        {mine ? (
          <p className="text-sm break-words whitespace-pre-wrap">{message.content}</p>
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

function EmptyConversation({ onPick }: { onPick: (starter: string) => void }) {
  return (
    <div className="my-auto flex flex-col items-center gap-5 py-6 text-center">
      <span className="flex size-12 shrink-0 items-center justify-center rounded-2xl bg-primary/10 text-primary">
        <SparklesIcon className="size-6" aria-hidden="true" />
      </span>
      <div className="grid max-w-md gap-1.5">
        <p className="text-lg font-semibold tracking-tight">Ask your project mentor</p>
        <p className="text-sm text-muted-foreground">
          The mentor knows this project, its stack and your roadmap. It explains, reviews and breaks
          work down rather than writing your project for you.
        </p>
      </div>
      <div className="grid w-full max-w-2xl gap-2 sm:grid-cols-3">
        {STARTERS.map((s) => (
          <button
            key={s}
            type="button"
            onClick={() => onPick(s)}
            className="rounded-xl border bg-card p-3 text-left text-sm shadow-xs transition-colors hover:border-primary/40 hover:bg-accent focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none"
          >
            {s}
          </button>
        ))}
      </div>
    </div>
  )
}

function Conversation({
  ideaId,
  conversationId,
  title,
  focusTask,
  initialDraft,
  onClearFocus,
  onDelete,
  ensureConversation,
}: {
  ideaId: string
  conversationId: string | null
  title: string
  focusTask: RoadmapTask | null
  initialDraft: string
  onClearFocus: (conversationId?: string) => void
  onDelete: (() => void) | null
  ensureConversation: () => Promise<string>
}) {
  const id = useId()
  const messages = useMessages(conversationId)
  const send = useSendMessage(ideaId)
  const [draft, setDraft] = useState(initialDraft)
  const [pending, setPending] = useState<string | null>(null)
  const scrollRef = useRef<HTMLDivElement>(null)
  const inputRef = useRef<HTMLTextAreaElement>(null)

  const ordered = [...(messages.data?.pages ?? [])].reverse().flatMap((p) => p.items)
  const count = ordered.length
  useEffect(() => {
    const el = scrollRef.current
    if (el) el.scrollTop = el.scrollHeight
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
    <section
      aria-label="Conversation"
      className="flex min-h-0 min-w-0 flex-col overflow-hidden rounded-xl border bg-background shadow-xs"
    >
      <div className="flex h-12 shrink-0 items-center justify-between gap-2 border-b px-4">
        <h2 className="truncate text-sm font-medium">{title}</h2>
        {onDelete && (
          <Button
            variant="ghost"
            size="icon"
            className="size-8 text-muted-foreground hover:text-destructive"
            aria-label={`Delete conversation ${title}`}
            onClick={onDelete}
          >
            <Trash2Icon />
          </Button>
        )}
      </div>

      <div ref={scrollRef} className="min-h-0 flex-1 overflow-y-auto bg-muted/30">
        <div className="mx-auto flex min-h-full w-full max-w-3xl flex-col p-4 sm:p-6">
          {messages.isError ? (
            <ErrorState message={messages.error.message} onRetry={() => void messages.refetch()} />
          ) : count === 0 && !pending ? (
            <EmptyConversation
              onPick={(s) => {
                setDraft(s)
                inputRef.current?.focus()
              }}
            />
          ) : (
            <>
              {messages.hasNextPage && (
                <div className="mb-4 flex justify-center">
                  <Button
                    variant="outline"
                    size="sm"
                    disabled={messages.isFetchingNextPage}
                    onClick={() => void messages.fetchNextPage()}
                  >
                    Load earlier messages
                  </Button>
                </div>
              )}
              <ol className="grid gap-5" aria-label="Messages">
                {ordered.map((m) => (
                  <Bubble key={m.id} message={m} />
                ))}
                {pending && (
                  <Bubble message={{ role: 'USER', content: pending, truncated: false }} pending />
                )}
              </ol>
              {pending && (
                <div className="mt-5 flex items-center gap-3">
                  <MentorAvatar />
                  <p
                    role="status"
                    aria-live="polite"
                    className="flex items-center gap-2 text-sm text-muted-foreground"
                  >
                    <LoaderCircleIcon className="size-4 animate-spin" aria-hidden="true" />
                    The mentor is thinking…
                  </p>
                </div>
              )}
            </>
          )}
        </div>
      </div>

      <form
        className="shrink-0 border-t bg-background p-3 sm:p-4"
        onSubmit={(event) => {
          event.preventDefault()
          void submit(draft)
        }}
      >
        <div className="mx-auto grid w-full max-w-3xl gap-2">
          {send.isError && !send.isPending && (
            <FormAlert>{mentorErrorMessage(send.error)}</FormAlert>
          )}
          {focusTask && (
            <div className="flex items-center justify-between gap-2 rounded-md bg-accent/60 px-3 py-1.5 text-sm">
              <span className="min-w-0 truncate">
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
          <div className="rounded-xl border bg-card shadow-xs focus-within:border-ring focus-within:ring-[3px] focus-within:ring-ring/50">
            <Textarea
              ref={inputRef}
              id={`${id}-question`}
              rows={2}
              maxLength={MAX_QUESTION}
              placeholder="Ask about your project…"
              className="max-h-48 min-h-14 resize-none border-0 bg-transparent shadow-none focus-visible:ring-0 dark:bg-transparent"
              value={draft}
              onChange={(event) => setDraft(event.target.value)}
              onKeyDown={(event) => {
                if (event.key === 'Enter' && (event.ctrlKey || event.metaKey)) {
                  event.preventDefault()
                  void submit(draft)
                }
              }}
            />
            <div className="flex items-center justify-between gap-2 px-3 pb-2">
              <span className="text-xs text-muted-foreground">
                <span className="hidden sm:inline">Ctrl+Enter to send · </span>
                {draft.length.toLocaleString()} / {MAX_QUESTION.toLocaleString()}
              </span>
              <Button type="submit" size="sm" disabled={!draft.trim() || send.isPending}>
                <SendIcon /> Send
              </Button>
            </div>
          </div>
        </div>
      </form>
    </section>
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
  const layoutRef = useRef<HTMLDivElement>(null)
  useFillViewport(layoutRef)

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

  const selectedTitle = list.find((c) => c.id === selected)?.title ?? 'New conversation'

  return (
    <div
      ref={layoutRef}
      className="flex h-[calc(100svh-5.5rem)] min-h-[32rem] flex-col gap-4 sm:h-[calc(100svh-6.5rem)] lg:h-[calc(100svh-7.5rem)]"
    >
      <header className="flex shrink-0 flex-wrap items-end justify-between gap-x-4 gap-y-2">
        <div className="grid min-w-0 gap-1">
          <Link
            to={`/ideas/${ideaId}`}
            className="inline-flex w-fit items-center gap-1 text-sm text-muted-foreground hover:text-foreground"
          >
            <ArrowLeftIcon className="size-4" aria-hidden="true" /> Back to the idea
          </Link>
          <h1 className="flex min-w-0 items-center gap-2 text-xl font-semibold tracking-tight sm:text-2xl">
            <BotIcon className="size-6 shrink-0 text-primary" aria-hidden="true" />
            <span className="truncate">Mentor{title ? `: ${title}` : ''}</span>
          </h1>
        </div>
        {roadmap.data && (
          <Link
            to={`/ideas/${ideaId}/roadmap`}
            className="inline-flex items-center gap-2 rounded-full border px-3 py-1 text-sm hover:bg-accent"
          >
            <MapIcon className="size-4 text-primary" aria-hidden="true" />
            Roadmap
            <span className="text-muted-foreground">
              · {roadmap.data.progress.percent}% complete
            </span>
          </Link>
        )}
      </header>

      <div className="grid min-h-0 flex-1 grid-rows-[auto_1fr] gap-3 lg:grid-cols-[16rem_1fr] lg:grid-rows-1 lg:gap-4">
        <aside
          aria-label="Conversations"
          className="flex min-h-0 min-w-0 items-center gap-2 lg:flex-col lg:items-stretch lg:rounded-xl lg:border lg:bg-sidebar lg:p-3"
        >
          <Button
            variant="outline"
            className="shrink-0 bg-background"
            disabled={create.isPending}
            onClick={() => create.mutate(undefined, { onSuccess: (c) => select(c.id) })}
          >
            <MessageSquarePlusIcon /> <span className="max-lg:sr-only">New conversation</span>
          </Button>
          <p className="hidden px-1 pt-2 text-xs font-medium tracking-wide text-muted-foreground uppercase lg:block">
            History
          </p>
          {conversations.isPending ? (
            <Card className="h-9 flex-1 animate-pulse lg:h-24 lg:flex-none" aria-busy="true" />
          ) : list.length === 0 ? (
            <p className="hidden px-1 text-sm text-muted-foreground lg:block">
              No conversations yet.
            </p>
          ) : (
            <ul className="flex min-w-0 flex-1 gap-1 overflow-x-auto lg:flex-col lg:overflow-x-visible lg:overflow-y-auto">
              {list.map((c) => (
                <li key={c.id} className="shrink-0 lg:shrink">
                  <button
                    type="button"
                    aria-current={c.id === selected ? 'true' : undefined}
                    onClick={() => select(c.id)}
                    className={cn(
                      'flex w-full max-w-[14rem] items-center gap-2 truncate rounded-md border px-3 py-2 text-left text-sm hover:bg-accent focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none lg:max-w-none lg:border-transparent',
                      c.id === selected
                        ? 'border-primary/30 bg-accent font-medium lg:border-transparent'
                        : 'text-muted-foreground',
                    )}
                  >
                    <MessageSquareIcon
                      className="hidden size-4 shrink-0 lg:block"
                      aria-hidden="true"
                    />
                    <span className="truncate">{c.title ?? 'New conversation'}</span>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </aside>

        <Conversation
          key={`${focusTask?.id ?? ''}-${action ?? ''}`}
          ideaId={ideaId}
          conversationId={selected}
          title={selectedTitle}
          focusTask={focusTask}
          initialDraft={initialDraft}
          onClearFocus={clearFocus}
          onDelete={selected ? () => setConfirmDelete(selected) : null}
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
