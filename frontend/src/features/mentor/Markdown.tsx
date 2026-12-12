import ReactMarkdown, { type Components } from 'react-markdown'
import remarkGfm from 'remark-gfm'

const components: Components = {
  a: ({ href, children }) => (
    <a
      href={href}
      target="_blank"
      rel="noopener noreferrer nofollow"
      className="text-primary underline underline-offset-4"
    >
      {children}
    </a>
  ),
  pre: ({ children }) => (
    <pre className="my-2 overflow-x-auto rounded-md bg-muted p-3 text-xs leading-relaxed">
      {children}
    </pre>
  ),
  code: ({ className, children }) => (
    <code className={className ?? 'rounded bg-muted px-1 py-0.5 text-[0.85em]'}>{children}</code>
  ),
  // No images: an AI answer has no reason to load remote content into the page.
  img: ({ alt }) => <span>{alt ? `[image: ${alt}]` : ''}</span>,
  table: ({ children }) => (
    <div className="my-2 overflow-x-auto">
      <table className="w-full border-collapse text-sm [&_td]:border [&_td]:px-2 [&_td]:py-1 [&_th]:border [&_th]:px-2 [&_th]:py-1">
        {children}
      </table>
    </div>
  ),
}

/**
 * Renders mentor answers as Markdown with GitHub extensions. Raw HTML in the text is dropped
 * (`skipHtml`), dangerous URLs (javascript:, data:) are removed by react-markdown's default URL
 * transform, and links open in a new tab without referrer or opener access.
 */
export function Markdown({ children }: { children: string }) {
  return (
    <div className="grid min-w-0 gap-2 text-sm leading-relaxed break-words [&_li]:my-0.5 [&_ol]:list-decimal [&_ol]:pl-5 [&_ul]:list-disc [&_ul]:pl-5 [&_h1]:mt-1 [&_h1]:text-base [&_h1]:font-semibold [&_h2]:mt-1 [&_h2]:text-[0.95rem] [&_h2]:font-semibold [&_h3]:font-semibold [&_blockquote]:border-l-2 [&_blockquote]:pl-3 [&_blockquote]:text-muted-foreground">
      <ReactMarkdown remarkPlugins={[remarkGfm]} skipHtml components={components}>
        {children}
      </ReactMarkdown>
    </div>
  )
}
