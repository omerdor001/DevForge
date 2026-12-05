import { useMutation } from '@tanstack/react-query'
import { DownloadIcon, ExternalLinkIcon, FileTextIcon, ListChecksIcon } from 'lucide-react'
import { useId, useState } from 'react'
import { ApiError } from '@/api/client'
import { roadmapApi } from '@/api/endpoints'
import type { GitHubExport } from '@/api/types'
import { FormAlert } from '@/components/common/FormAlert'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogTitle } from '@/components/ui/dialog'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'

const REPOSITORY = /^[A-Za-z0-9][A-Za-z0-9-]*\/[A-Za-z0-9._-]+$/
const STORAGE_KEY = 'devforge.github-repository'

function saveFile({ blob, filename }: { blob: Blob; filename: string }) {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  document.body.append(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(url)
}

function message(error: unknown) {
  return error instanceof ApiError ? error.message : 'Something went wrong. Please try again.'
}

/** "Export" on the roadmap: download Markdown, or create GitHub issues for the open tasks. */
export function ExportMenu({
  roadmapId,
  githubEnabled,
}: {
  roadmapId: string
  githubEnabled: boolean
}) {
  const [githubOpen, setGithubOpen] = useState(false)
  const markdown = useMutation({
    mutationFn: () => roadmapApi.exportMarkdown(roadmapId),
    onSuccess: saveFile,
  })

  return (
    <>
      <DropdownMenu>
        <DropdownMenuTrigger asChild>
          <Button variant="outline" disabled={markdown.isPending}>
            <DownloadIcon /> Export
          </Button>
        </DropdownMenuTrigger>
        <DropdownMenuContent align="end" className="w-56">
          <DropdownMenuItem onSelect={() => markdown.mutate()}>
            <FileTextIcon /> Download Markdown
          </DropdownMenuItem>
          <DropdownMenuItem onSelect={() => setGithubOpen(true)}>
            <ListChecksIcon /> Create GitHub issues…
          </DropdownMenuItem>
        </DropdownMenuContent>
      </DropdownMenu>
      {markdown.isError && (
        <div className="basis-full">
          <FormAlert>{message(markdown.error)}</FormAlert>
        </div>
      )}
      <Dialog open={githubOpen} onOpenChange={setGithubOpen}>
        <DialogContent className="max-w-lg">
          <DialogTitle>Create GitHub issues</DialogTitle>
          <DialogDescription>
            One issue per open task, with its acceptance criteria as a checklist. Tasks that already
            have an issue in the repository are not created again.
          </DialogDescription>
          {githubEnabled ? (
            <GitHubForm roadmapId={roadmapId} />
          ) : (
            <p className="text-sm">
              GitHub export is not set up on this server. Add a <code>GITHUB_TOKEN</code> (a
              fine-grained token with &ldquo;Issues: read and write&rdquo; access) to the{' '}
              <code>.env</code> file and restart the backend.
            </p>
          )}
        </DialogContent>
      </Dialog>
    </>
  )
}

function GitHubForm({ roadmapId }: { roadmapId: string }) {
  const inputId = useId()
  const [repository, setRepository] = useState(() => localStorage.getItem(STORAGE_KEY) ?? '')
  const valid = REPOSITORY.test(repository.trim())
  const exporter = useMutation({
    mutationFn: (repo: string) => roadmapApi.exportToGitHub(roadmapId, repo),
    onSuccess: (_, repo) => localStorage.setItem(STORAGE_KEY, repo),
  })

  return (
    <form
      className="grid gap-4"
      onSubmit={(event) => {
        event.preventDefault()
        if (valid) exporter.mutate(repository.trim())
      }}
    >
      <div className="grid gap-2">
        <Label htmlFor={inputId}>Repository</Label>
        <Input
          id={inputId}
          placeholder="owner/name"
          value={repository}
          onChange={(e) => setRepository(e.target.value)}
          aria-invalid={repository !== '' && !valid}
          autoComplete="off"
        />
      </div>
      {exporter.isError && <FormAlert>{message(exporter.error)}</FormAlert>}
      {exporter.data && <ExportResult result={exporter.data} />}
      <Button type="submit" disabled={!valid || exporter.isPending}>
        {exporter.isPending ? 'Creating issues…' : 'Create issues'}
      </Button>
    </form>
  )
}

function ExportResult({ result }: { result: GitHubExport }) {
  const { created, existing, skipped, repository } = result
  return (
    <div role="status" className="grid gap-2 text-sm">
      <p>
        {created.length === 0
          ? `No new issues: every open task already has one in ${repository}.`
          : `Created ${created.length} issue${created.length === 1 ? '' : 's'} in ${repository}.`}
        {existing.length > 0 && ` ${existing.length} already existed.`}
        {skipped > 0 &&
          ` ${skipped} done or skipped task${skipped === 1 ? ' was' : 's were'} left out.`}
      </p>
      {created.length > 0 && (
        <ul className="grid max-h-48 gap-1 overflow-y-auto">
          {created.map((issue) => (
            <li key={issue.taskId}>
              <a
                href={issue.url}
                target="_blank"
                rel="noreferrer"
                className="inline-flex items-center gap-1 underline-offset-4 hover:underline"
              >
                #{issue.number} {issue.title} <ExternalLinkIcon className="size-3" aria-hidden />
              </a>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
