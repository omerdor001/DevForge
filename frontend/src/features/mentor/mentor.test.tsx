import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'

import type { MentorConversation, MentorMessage, SendMessageRequest } from '@/api/types'
import { ideaDetail, roadmap } from '@/test/fixtures'
import { renderApp } from '@/test/render'
import { problem, server, signIn } from '@/test/server'

import { Markdown } from './Markdown'

const IDEA_ID = ideaDetail.summary.id
const CONVERSATION_ID = 'ffffffff-ffff-ffff-ffff-ffffffffffff'

function conversation(overrides: Partial<MentorConversation> = {}): MentorConversation {
  return {
    id: CONVERSATION_ID,
    ideaId: IDEA_ID,
    title: null,
    messageCount: 0,
    createdAt: '2026-12-04T10:00:00Z',
    updatedAt: '2026-12-04T10:00:00Z',
    ...overrides,
  }
}

function message(
  seq: number,
  role: MentorMessage['role'],
  content: string,
  taskId: string | null = null,
): MentorMessage {
  return {
    id: `00000000-0000-0000-0000-${String(seq).padStart(12, '0')}`,
    seq,
    role,
    content,
    truncated: false,
    taskId,
    createdAt: '2026-12-04T10:00:00Z',
  }
}

/**
 * A conversation whose messages live on the "server": sent exchanges show up in later history
 * requests, like the real API.
 */
function storedMessages() {
  const stored: MentorMessage[] = []
  return {
    stored,
    get: () => HttpResponse.json({ items: [...stored], hasMore: false }),
    record: (body: SendMessageRequest) => {
      const question = message(stored.length + 1, 'USER', body.content, body.taskId ?? null)
      const answer = message(
        stored.length + 2,
        'ASSISTANT',
        '1. List the stories.',
        body.taskId ?? null,
      )
      stored.push(question, answer)
      return HttpResponse.json({
        question,
        answer,
        conversation: conversation({ messageCount: stored.length }),
      })
    },
  }
}

function withIdea() {
  server.use(http.get(`/api/v1/ideas/${IDEA_ID}`, () => HttpResponse.json(ideaDetail)))
}

describe('mentor markdown', () => {
  it('renders formatting and code but keeps HTML and script URLs inert', () => {
    const { container } = render(
      <Markdown>
        {[
          '**Bold** and `code`',
          '',
          '<script>window.hacked = true</script>',
          '',
          '<img src="x" onerror="window.hacked = true">',
          '',
          '[click me](javascript:alert(1)) and [docs](https://example.com/docs)',
          '',
          '![tracker](https://evil.example/pixel.png)',
          '',
          '```java',
          'class Parser {}',
          '```',
        ].join('\n')}
      </Markdown>,
    )

    expect(screen.getByText('Bold').tagName).toBe('STRONG')
    expect(container.querySelector('pre code')).toHaveTextContent('class Parser {}')
    expect(container.querySelector('script')).toBeNull()
    expect(container.querySelector('img')).toBeNull()
    expect(container.querySelector('[onerror]')).toBeNull()
    expect(screen.getByText('[image: tracker]')).toBeInTheDocument()
    const unsafe = screen.getByText('click me').closest('a')
    expect(unsafe?.getAttribute('href') ?? '').not.toMatch(/javascript:/i)
    const docs = screen.getByRole('link', { name: 'docs' })
    expect(docs).toHaveAttribute('href', 'https://example.com/docs')
    expect(docs).toHaveAttribute('rel', 'noopener noreferrer nofollow')
    expect((window as unknown as { hacked?: boolean }).hacked).toBeUndefined()
  })
})

describe('mentor page', () => {
  it('creates a conversation on the first question and shows the answer', async () => {
    const user = userEvent.setup()
    signIn()
    withIdea()
    const sent: SendMessageRequest[] = []
    let created = false
    server.use(
      http.get(`/api/v1/ideas/${IDEA_ID}/mentor/conversations`, () =>
        HttpResponse.json(
          created ? [conversation({ title: 'How do I start?', messageCount: 2 })] : [],
        ),
      ),
      http.post(`/api/v1/ideas/${IDEA_ID}/mentor/conversations`, () => {
        created = true
        return HttpResponse.json(conversation(), { status: 201 })
      }),
      http.get(`/api/v1/mentor/conversations/${CONVERSATION_ID}/messages`, () =>
        HttpResponse.json({ items: [], hasMore: false }),
      ),
      http.post(`/api/v1/mentor/conversations/${CONVERSATION_ID}/messages`, async ({ request }) => {
        sent.push((await request.json()) as SendMessageRequest)
        return HttpResponse.json({
          question: message(1, 'USER', 'How do I start?'),
          answer: message(2, 'ASSISTANT', 'Start with the **importer**.'),
          conversation: conversation({ title: 'How do I start?', messageCount: 2 }),
        })
      }),
    )
    const { router } = renderApp(`/ideas/${IDEA_ID}/mentor`)

    expect(await screen.findByText('Ask your project mentor')).toBeInTheDocument()
    await user.type(screen.getByLabelText('Your question'), 'How do I start?')
    await user.click(screen.getByRole('button', { name: 'Send' }))

    const messages = await screen.findByRole('list', { name: 'Messages' })
    expect(await within(messages).findByText('importer')).toHaveProperty('tagName', 'STRONG')
    expect(within(messages).getByText('How do I start?')).toBeInTheDocument()
    expect(sent).toEqual([{ content: 'How do I start?' }])
    expect(router.state.location.search).toContain(`c=${CONVERSATION_ID}`)
    expect(screen.getByLabelText('Your question')).toHaveValue('')
  })

  it('keeps the question when sending fails', async () => {
    const user = userEvent.setup()
    signIn()
    withIdea()
    server.use(
      http.get(`/api/v1/ideas/${IDEA_ID}/mentor/conversations`, () =>
        HttpResponse.json([conversation({ title: 'Earlier', messageCount: 2 })]),
      ),
      http.get(`/api/v1/mentor/conversations/${CONVERSATION_ID}/messages`, () =>
        HttpResponse.json({
          items: [message(1, 'USER', 'Hi'), message(2, 'ASSISTANT', 'Hello!')],
          hasMore: false,
        }),
      ),
      http.post(`/api/v1/mentor/conversations/${CONVERSATION_ID}/messages`, () =>
        problem(429, 'RATE_LIMITED', 'Too many requests', { status: 429 }),
      ),
    )
    renderApp(`/ideas/${IDEA_ID}/mentor`)

    expect(await screen.findByText('Hello!')).toBeInTheDocument()
    await user.type(screen.getByLabelText('Your question'), 'Another question')
    await user.click(screen.getByRole('button', { name: 'Send' }))

    expect(await screen.findByText(/asked a lot of questions/)).toBeInTheDocument()
    expect(screen.getByLabelText('Your question')).toHaveValue('Another question')
  })

  it('asks about a roadmap task from a quick action', async () => {
    const user = userEvent.setup()
    signIn()
    withIdea()
    const sent: SendMessageRequest[] = []
    const messages = storedMessages()
    server.use(
      http.get(`/api/v1/ideas/${IDEA_ID}/roadmap`, () => HttpResponse.json(roadmap())),
      http.get(`/api/v1/ideas/${IDEA_ID}/mentor/conversations`, () =>
        HttpResponse.json([conversation({ title: 'Planning', messageCount: 0 })]),
      ),
      http.get(`/api/v1/mentor/conversations/${CONVERSATION_ID}/messages`, messages.get),
      http.post(`/api/v1/mentor/conversations/${CONVERSATION_ID}/messages`, async ({ request }) => {
        const body = (await request.json()) as SendMessageRequest
        sent.push(body)
        return messages.record(body)
      }),
    )
    renderApp(`/ideas/${IDEA_ID}/mentor?task=t-scope&action=breakdown`)

    expect(await screen.findByText('Define MVP scope')).toBeInTheDocument()
    await waitFor(() =>
      expect(screen.getByLabelText('Your question')).toHaveValue(
        'Break this task down into small, ordered steps I can finish one at a time.',
      ),
    )
    await user.click(screen.getByRole('button', { name: 'Send' }))

    await waitFor(() =>
      expect(sent).toEqual([
        {
          content: 'Break this task down into small, ordered steps I can finish one at a time.',
          taskId: 't-scope',
        },
      ]),
    )
    // Sending clears the quick action, which re-mounts the conversation panel: query afresh.
    await waitFor(() => expect(screen.getByText('List the stories.')).toBeInTheDocument())
    await waitFor(() => expect(screen.queryByText(/About task/)).not.toBeInTheDocument())
  })

  it('keeps a sent exchange when an older history response arrives after it', async () => {
    const user = userEvent.setup()
    signIn()
    withIdea()
    const messages = storedMessages()
    let posted!: () => void
    const postDone = new Promise<void>((resolve) => (posted = resolve))
    let staleDelivered = false
    let historyRequests = 0
    server.use(
      http.get(`/api/v1/ideas/${IDEA_ID}/mentor/conversations`, () =>
        HttpResponse.json([conversation({ title: 'Planning' })]),
      ),
      http.get(`/api/v1/mentor/conversations/${CONVERSATION_ID}/messages`, async () => {
        historyRequests += 1
        if (historyRequests > 1) return messages.get()
        // The first history request is answered with the state before the question was sent,
        // but only delivered after the send has completed (a slow network).
        const snapshot = HttpResponse.json({ items: [...messages.stored], hasMore: false })
        await postDone
        await new Promise((resolve) => setTimeout(resolve, 50))
        staleDelivered = true
        return snapshot
      }),
      http.post(`/api/v1/mentor/conversations/${CONVERSATION_ID}/messages`, async ({ request }) => {
        const response = messages.record((await request.json()) as SendMessageRequest)
        posted()
        return response
      }),
    )
    renderApp(`/ideas/${IDEA_ID}/mentor`)

    await user.type(await screen.findByLabelText('Your question'), 'Where do I start?')
    await user.click(screen.getByRole('button', { name: 'Send' }))
    expect(await screen.findByText('List the stories.')).toBeInTheDocument()

    await waitFor(() => expect(staleDelivered).toBe(true))
    await new Promise((resolve) => setTimeout(resolve, 100))
    expect(screen.getByText('Where do I start?')).toBeInTheDocument()
    expect(screen.getByText('List the stories.')).toBeInTheDocument()
  })

  it('keeps the new conversation selected after a quick action creates it', async () => {
    const user = userEvent.setup()
    signIn()
    withIdea()
    let created = false
    // Like the server: once sent, the exchange is part of the history. (The history request for
    // the new conversation may start before or after the send completes.)
    const exchange = {
      question: message(1, 'USER', 'Which tests?', 't-scope'),
      answer: message(2, 'ASSISTANT', 'Test the empty input.', 't-scope'),
      conversation: conversation({ messageCount: 2 }),
    }
    let sent = false
    server.use(
      http.get(`/api/v1/ideas/${IDEA_ID}/roadmap`, () => HttpResponse.json(roadmap())),
      http.get(`/api/v1/ideas/${IDEA_ID}/mentor/conversations`, () =>
        HttpResponse.json(created ? [conversation({ messageCount: 2 })] : []),
      ),
      http.post(`/api/v1/ideas/${IDEA_ID}/mentor/conversations`, () => {
        created = true
        return HttpResponse.json(conversation(), { status: 201 })
      }),
      http.get(`/api/v1/mentor/conversations/${CONVERSATION_ID}/messages`, () =>
        HttpResponse.json({
          items: sent ? [exchange.question, exchange.answer] : [],
          hasMore: false,
        }),
      ),
      http.post(`/api/v1/mentor/conversations/${CONVERSATION_ID}/messages`, () => {
        sent = true
        return HttpResponse.json(exchange)
      }),
    )
    const { router } = renderApp(`/ideas/${IDEA_ID}/mentor?task=t-scope&action=tests`)

    await waitFor(() =>
      expect(screen.getByLabelText('Your question')).toHaveValue(
        'Which tests should I write for this task, and which edge cases should they cover?',
      ),
    )
    await user.click(screen.getByRole('button', { name: 'Send' }))

    // Sending clears the quick action, which re-mounts the conversation panel: query afresh.
    await waitFor(() => expect(screen.getByText('Test the empty input.')).toBeInTheDocument())
    await waitFor(() => expect(router.state.location.search).toBe(`?c=${CONVERSATION_ID}`))
  })

  it('loads earlier messages with the cursor', async () => {
    const user = userEvent.setup()
    signIn()
    withIdea()
    const befores: (string | null)[] = []
    server.use(
      http.get(`/api/v1/ideas/${IDEA_ID}/mentor/conversations`, () =>
        HttpResponse.json([conversation({ title: 'Long one', messageCount: 4 })]),
      ),
      http.get(`/api/v1/mentor/conversations/${CONVERSATION_ID}/messages`, ({ request }) => {
        const before = new URL(request.url).searchParams.get('before')
        befores.push(before)
        return HttpResponse.json(
          before === '3'
            ? {
                items: [
                  message(1, 'USER', 'Oldest question'),
                  message(2, 'ASSISTANT', 'Oldest answer'),
                ],
                hasMore: false,
              }
            : {
                items: [
                  message(3, 'USER', 'Newer question'),
                  message(4, 'ASSISTANT', 'Newer answer'),
                ],
                hasMore: true,
              },
        )
      }),
    )
    renderApp(`/ideas/${IDEA_ID}/mentor`)

    expect(await screen.findByText('Newer answer')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Load earlier messages' }))

    expect(await screen.findByText('Oldest answer')).toBeInTheDocument()
    const items = within(screen.getByRole('list', { name: 'Messages' })).getAllByRole('listitem')
    expect(items[0]).toHaveTextContent('Oldest question')
    expect(items[3]).toHaveTextContent('Newer answer')
    expect(befores).toEqual([null, '3'])
    expect(screen.queryByRole('button', { name: 'Load earlier messages' })).not.toBeInTheDocument()
  })
})
