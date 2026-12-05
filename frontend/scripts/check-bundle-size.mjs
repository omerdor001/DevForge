// Bundle-size budget, checked in CI after `npm run build`.
// Sizes are gzip bytes, which is what users download. Raise a budget deliberately, in review.
import { readdirSync, readFileSync } from 'node:fs'
import path from 'node:path'
import { gzipSync } from 'node:zlib'

const BUDGET_KB = {
  /** The entry chunk every visitor downloads (framework, router, query client, app shell). */
  entry: 180,
  /** Any lazily loaded chunk (a page or a shared library chunk). */
  chunk: 100,
  /** All JavaScript together. */
  total: 400,
}

const dist = path.resolve(import.meta.dirname, '..', 'dist')
const html = readFileSync(path.join(dist, 'index.html'), 'utf8')
const entryName = html.match(/<script[^>]+src="\/assets\/([^"]+\.js)"/)?.[1]
if (!entryName) {
  console.error('Could not find the entry script in dist/index.html. Run `npm run build` first.')
  process.exit(1)
}

const assets = path.join(dist, 'assets')
const chunks = readdirSync(assets)
  .filter((f) => f.endsWith('.js'))
  .map((file) => ({ file, kb: gzipSync(readFileSync(path.join(assets, file))).length / 1024 }))
  .sort((a, b) => b.kb - a.kb)

const problems = []
let total = 0
for (const { file, kb } of chunks) {
  total += kb
  const limit = file === entryName ? BUDGET_KB.entry : BUDGET_KB.chunk
  if (kb > limit) problems.push(`${file}: ${kb.toFixed(1)} kB gzip > ${limit} kB`)
}
if (total > BUDGET_KB.total) problems.push(`all JavaScript: ${total.toFixed(1)} kB gzip > ${BUDGET_KB.total} kB`)

const entry = chunks.find((c) => c.file === entryName)
console.log(
  `Entry ${entryName}: ${entry.kb.toFixed(1)} kB gzip (budget ${BUDGET_KB.entry}); ` +
    `largest lazy chunk ${chunks.find((c) => c.file !== entryName)?.kb.toFixed(1) ?? 0} kB ` +
    `(budget ${BUDGET_KB.chunk}); total ${total.toFixed(1)} kB (budget ${BUDGET_KB.total}).`,
)
if (problems.length > 0) {
  console.error('Bundle budget exceeded:\n- ' + problems.join('\n- '))
  process.exit(1)
}
