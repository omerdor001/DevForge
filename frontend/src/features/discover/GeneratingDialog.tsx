import { SparklesIcon } from 'lucide-react'

import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogTitle } from '@/components/ui/dialog'

/**
 * Pop-up shown while the AI works on a search, generation or refinement.
 * Closing it only hides the pop-up: the job keeps running and results appear on the page.
 */
export function GeneratingDialog({
  open,
  onDismiss,
}: {
  open: boolean
  onDismiss: () => void
}) {
  return (
    <Dialog open={open} onOpenChange={(next) => !next && onDismiss()}>
      <DialogContent className="justify-items-center text-center">
        <div className="relative flex size-16 items-center justify-center" aria-hidden="true">
          <span className="absolute inset-0 animate-ping rounded-full bg-primary/20" />
          <span className="relative flex size-14 items-center justify-center rounded-full bg-primary/10">
            <SparklesIcon className="size-7 animate-pulse text-primary" />
          </span>
        </div>
        <DialogTitle>AI is generating your project ideas</DialogTitle>
        <DialogDescription>
          This usually takes 20–60 seconds. You can close this window — your results will appear on
          the page when they're ready.
        </DialogDescription>
        <Button variant="outline" onClick={onDismiss}>
          Keep browsing
        </Button>
      </DialogContent>
    </Dialog>
  )
}
