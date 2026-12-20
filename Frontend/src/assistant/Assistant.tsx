// The assistant as the app mounts it: launcher(s), the frame, and inside it the welcome or the conversation.
import { useEffect, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import { Composer } from './composer'
import type { AssistantData, View } from './contract'
import { AssistantFrame, Launcher, Welcome } from './panel'
import { RunView } from './run'
import { MessageScroller } from './scroller'
import { useAssistant } from './service'

type Slots = { row?: Element | null; icon?: Element | null }

type Props = {
  name: string
  slots?: Slots
  /** Told when the assistant opens, closes or changes its layout: the shell makes room. */
  onView?: (view: View) => void
  /** Where the conversations come from: the service, or the workbench's recordings. The same one for the whole life of the page. */
  useData?: () => AssistantData
}

export function Assistant({ name, slots, onView, useData = useAssistant }: Props) {
  const [view, setView] = useState<View>('closed')
  useEffect(() => onView?.(view), [view, onView])
  const data = useData()
  const scroll = useRef<HTMLDivElement>(null)
  // The conversation lives here, outside the frame, so closing it or changing its layout loses nothing.
  const launcher = (variant: 'row' | 'icon', host?: Element | null) => {
    const node = <Launcher variant={variant} open={view !== 'closed'} onToggle={() => setView(view === 'closed' ? 'docked' : 'closed')} />
    return slots ? host && createPortal(node, host) : node
  }
  return (
    <>
      {launcher('row', slots?.row)}
      {launcher('icon', slots?.icon)}
      <AssistantFrame
        view={view}
        onView={setView}
        sessions={data.sessions}
        current={data.current}
        onOpen={data.open}
        onSettle={data.settle}
        onFresh={data.fresh}
        look={data.look}
        empty={!data.turns.length}
        scroll={scroll}
        rail={<MessageScroller turns={data.turns} scroll={scroll} />}
        composer={<Composer locked={data.status === 'approval'} busy={data.status === 'working'} onSend={data.ask} />}
      >
        {data.turns.length ? <RunView turns={data.turns} onDecide={data.decide} /> : <Welcome name={name} />}
      </AssistantFrame>
    </>
  )
}
