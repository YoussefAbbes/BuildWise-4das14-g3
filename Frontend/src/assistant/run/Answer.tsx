// The model's answer. It is Markdown written by a machine from data other people typed: no raw HTML, no remote images, web links only.
import { memo, type ComponentProps, type ReactNode } from 'react'
import Markdown, { type Components } from 'react-markdown'
import remarkGfm from 'remark-gfm'
import { glue, useGT } from '../i18n'

/** A wide table scrolls inside its own box, which the keyboard can reach. */
function Table({ children }: { children?: ReactNode }) {
  const gt = useGT()
  return <div className="ai-run-table" tabIndex={0} role="region" aria-label={gt('Table')}><table>{children}</table></div>
}

const parts: Components = {
  table: ({ children }) => <Table>{children}</Table>,
  a: ({ href, children }) => (href ? <a href={href} target="_blank" rel="noopener noreferrer">{children}</a> : <>{children}</>),
  img: ({ alt }) => <>{alt}</>, // loading it would tell its server who reads this
  h1: 'h4', h2: 'h4', h3: 'h4', h4: 'h5', h5: 'h5', h6: 'h5', // under the turn's own h3
}
const webOnly = (url: string) => (/^https?:\/\//i.test(url) ? url : undefined)
// A single tilde is "about" in a construction answer (~14 t), not struck-out text.
const plugins: ComponentProps<typeof Markdown>['remarkPlugins'] = [[remarkGfm, { singleTilde: false }]]

/** Memoised: while a later question works, the turns are rendered again at every poll. */
export const Answer = memo(function Answer({ text }: { text: string }) {
  return (
    <div className="ai-run-answer" dir="auto">
      <Markdown remarkPlugins={plugins} skipHtml urlTransform={webOnly} components={parts}>{glue(text.replace(/<br\s*\/?>/gi, ' '))}</Markdown>
    </div>
  )
})
