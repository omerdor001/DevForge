import {
  type InfiniteData,
  useInfiniteQuery,
  useMutation,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query'

import { ApiError } from '@/api/client'
import { mentorApi, queryKeys } from '@/api/endpoints'
import type { MentorConversation, MentorExchange, MentorMessagePage } from '@/api/types'

export const MAX_QUESTION = 8000

/** Quick actions launched from a roadmap task (`?task=…&action=…`). */
export const TASK_ACTIONS: Record<string, string> = {
  breakdown: 'Break this task down into small, ordered steps I can finish one at a time.',
  tests: 'Which tests should I write for this task, and which edge cases should they cover?',
}

export function useConversations(ideaId: string) {
  return useQuery({
    queryKey: queryKeys.mentorConversations(ideaId),
    queryFn: ({ signal }) => mentorApi.list(ideaId, signal),
  })
}

/** Newest page first; `fetchNextPage` loads older messages. */
export function useMessages(conversationId: string | null) {
  return useInfiniteQuery({
    queryKey: queryKeys.mentorMessages(conversationId ?? 'none'),
    queryFn: ({ pageParam, signal }) =>
      mentorApi.messages(conversationId as string, pageParam, signal),
    initialPageParam: undefined as number | undefined,
    getNextPageParam: (last: MentorMessagePage) =>
      last.hasMore && last.items[0] ? last.items[0].seq : undefined,
    enabled: conversationId !== null,
  })
}

export function useCreateConversation(ideaId: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: () => mentorApi.create(ideaId),
    onSuccess: (conversation) => {
      queryClient.setQueryData<MentorConversation[]>(
        queryKeys.mentorConversations(ideaId),
        (list) => [conversation, ...(list ?? [])],
      )
    },
  })
}

export function useDeleteConversation(ideaId: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (conversationId: string) => mentorApi.delete(conversationId),
    onSuccess: (_result, conversationId) => {
      queryClient.setQueryData<MentorConversation[]>(
        queryKeys.mentorConversations(ideaId),
        (list) => list?.filter((c) => c.id !== conversationId),
      )
      queryClient.removeQueries({ queryKey: queryKeys.mentorMessages(conversationId) })
    },
  })
}

/** Adds a stored exchange to the newest messages page and refreshes the conversation entry. */
export function appendExchange(
  data: InfiniteData<MentorMessagePage, number | undefined> | undefined,
  exchange: MentorExchange,
): InfiniteData<MentorMessagePage, number | undefined> {
  if (!data || data.pages.length === 0) {
    return {
      pages: [{ items: [exchange.question, exchange.answer], hasMore: false }],
      pageParams: [undefined],
    }
  }
  const [newest, ...older] = data.pages
  return {
    ...data,
    pages: [
      { ...newest!, items: [...newest!.items, exchange.question, exchange.answer] },
      ...older,
    ],
  }
}

export function useSendMessage(ideaId: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({
      conversationId,
      content,
      taskId,
    }: {
      conversationId: string
      content: string
      taskId?: string
    }) => mentorApi.send(conversationId, { content, taskId }),
    onSuccess: (exchange, { conversationId }) => {
      const key = queryKeys.mentorMessages(conversationId)
      // A history request still in flight was answered before this exchange existed; when it
      // lands it would replace the cache and the new question and answer would vanish.
      const historyInFlight = queryClient.isFetching({ queryKey: key }) > 0
      queryClient.setQueryData<InfiniteData<MentorMessagePage, number | undefined>>(key, (data) =>
        appendExchange(data, exchange),
      )
      // Refetching cancels that request and loads the server's copy, which includes the exchange.
      if (historyInFlight) void queryClient.invalidateQueries({ queryKey: key })
      queryClient.setQueryData<MentorConversation[]>(
        queryKeys.mentorConversations(ideaId),
        (list) =>
          list && [exchange.conversation, ...list.filter((c) => c.id !== exchange.conversation.id)],
      )
    },
  })
}

export function mentorErrorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.code === 'RATE_LIMITED') {
      return 'You have asked a lot of questions in the last hour. Take a short break and try again.'
    }
    if (error.code === 'VALIDATION_FAILED' && error.fieldErrors[0]) {
      return `${error.fieldErrors[0].field} ${error.fieldErrors[0].message}`
    }
    return error.message
  }
  return 'Something went wrong. Please try again.'
}
