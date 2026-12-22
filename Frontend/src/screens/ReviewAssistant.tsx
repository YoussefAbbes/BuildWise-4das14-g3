// « Décrire le travail » : une phrase, écrite ou dictée, devient un avis proposé dans le formulaire en dessous. Rien n'est enregistré ici.
import { useEffect, useRef, useState } from 'react'
import { SPEECH_URL } from '../config'
import { ApiError } from '../api/http'
import { analyseReview, transcribe, type Draft } from '../api/stream'
import { criteria, workerById, workers } from '../mock/data'
import { useMock } from '../mock/store'
import { Btn } from '../ui/kit'
import { Icon } from './Icons'
import './review-assistant.css'

const MAX_SECONDS = 60, MAX_WORKERS = 300
type Step = 'idle' | 'recording' | 'transcribing' | 'analysing'

/** Données d'exemple : aucune IA, une réponse préparée sur le premier ouvrier cité. */
const example = (text: string): Draft => ({
  workerId: workers.find((w) => w.fullName.toLowerCase().split(' ').some((n) => n.length > 2 && text.toLowerCase().includes(n)))?.id ?? null,
  marks: [5, 4, 2, null, null], comment: text.trim(),
})

export function ReviewAssistant({ onDraft }: { onDraft: (d: Draft) => void }) {
  const { live } = useMock()
  const [text, setText] = useState(''), [step, setStep] = useState<Step>('idle'), [error, setError] = useState(''), [result, setResult] = useState<Draft | null>(null)
  const [seconds, setSeconds] = useState(0)
  const recorder = useRef<MediaRecorder | null>(null), job = useRef<AbortController | null>(null), meter = useRef<HTMLSpanElement>(null)
  useEffect(() => () => { job.current?.abort(); if (recorder.current?.state === 'recording') { recorder.current.onstop = null; recorder.current.stop() } recorder.current?.stream.getTracks().forEach((t) => t.stop()) }, [])
  useEffect(() => {
    if (step !== 'recording') return
    setSeconds(0)
    const t = setInterval(() => setSeconds((s) => s + 1), 1000), end = setTimeout(() => recorder.current?.stop(), MAX_SECONDS * 1000)
    return () => { clearInterval(t); clearTimeout(end) }
  }, [step])

  const run = async (work: (signal: AbortSignal) => Promise<void>) => {
    job.current?.abort()
    const mine = job.current = new AbortController()
    setError(''); setResult(null)
    try { await work(mine.signal) }
    catch (e) { if (!mine.signal.aborted) setError(e instanceof ApiError ? e.message : 'L’analyse a échoué : réessayez.') }
    finally { if (!mine.signal.aborted) setStep('idle') }
  }
  const analyse = async (sentence: string, signal: AbortSignal) => {
    if (!workers.length) throw new ApiError(422, 'Aucun ouvrier n’est chargé : l’avis ne peut pas être proposé. Votre phrase est gardée.')
    setStep('analysing')
    const draft = live ? await analyseReview(sentence, workers.slice(0, MAX_WORKERS).map(({ id, fullName }) => ({ id, fullName })), signal) : example(sentence)
    if (signal.aborted) return
    setResult(draft); onDraft(draft)
  }

  const record = async () => {
    setError(''); setResult(null)
    try {
      const mic = await navigator.mediaDevices.getUserMedia({ audio: true })
      const rec = recorder.current = new MediaRecorder(mic), parts: Blob[] = []
      const audio = new AudioContext(), level = audio.createAnalyser(), wave = new Uint8Array(level.fftSize)
      audio.createMediaStreamSource(mic).connect(level)
      const draw = () => { // le volume réel du micro, sans passer par React à chaque image
        if (rec.state !== 'recording') return
        level.getByteTimeDomainData(wave)
        meter.current?.style.setProperty('--level', Math.min(1, Math.max(...wave.map((v) => Math.abs(v - 128))) / 60).toFixed(2))
        requestAnimationFrame(draw)
      }
      rec.ondataavailable = (e) => parts.push(e.data)
      rec.onstop = () => {
        mic.getTracks().forEach((t) => t.stop()); void audio.close()
        void run(async (signal) => {
          setStep('transcribing')
          const said = await transcribe(new Blob(parts, { type: rec.mimeType }), workers.slice(0, MAX_WORKERS).map((w) => w.fullName), signal)
          if (!said) throw new ApiError(422, 'Aucune parole reconnue : parlez plus près du micro.')
          setText(said)
          await analyse(said, signal)
        })
      }
      rec.start(); setStep('recording'); draw()
    } catch {
      // refus de l'utilisateur, pas de micro, ou page ouverte sans HTTPS (le navigateur n'autorise alors que localhost)
      setStep('idle'); setError('Le micro n’est pas accessible : autorisez-le dans le navigateur, ou écrivez la phrase.')
    }
  }

  const missing = result ? [...(result.workerId ? [] : ['l’ouvrier']), ...criteria.filter((_, i) => result.marks[i] == null).map((c) => c.toLowerCase())] : []
  const busy = step === 'transcribing' || step === 'analysing'
  return (
    <form className="assist" data-step={step} onSubmit={(e) => { e.preventDefault(); void run((signal) => analyse(text, signal)) }}>
      <label>
        <span>Décrivez le travail en une phrase</span>
        <textarea rows={2} maxLength={2000} value={text} readOnly={step !== 'idle'} onChange={(e) => setText(e.target.value)} placeholder="Ali a fini le mur à temps, travail très propre, mais il ne portait pas son casque." />
      </label>
      <div className="assist-foot">
        <p role="status">
          {step === 'recording' && <><span ref={meter} className="assist-level" aria-hidden="true">{[0.5, 0.8, 1, 0.7, 0.4].map((k) => <i key={k} style={{ '--k': k } as React.CSSProperties} />)}</span>Je vous écoute, {seconds} s</>}
          {step === 'transcribing' && 'Transcription…'}
          {step === 'analysing' && 'Analyse de la phrase…'}
          {step === 'idle' && result && <><Icon name="check" size={16} />{result.workerId ? `Avis proposé pour ${workerById(result.workerId).fullName}. ` : 'Avis proposé. '}{missing.length ? `À compléter : ${missing.join(', ')}.` : 'Vérifiez-le avant de l’envoyer.'}{!live && ' (exemple : réponse préparée, aucune IA appelée)'}</>}
        </p>
        {SPEECH_URL && (step === 'recording'
          ? <Btn kind="danger" icon="stop" onClick={() => recorder.current?.stop()}>Terminer</Btn>
          : <Btn icon="mic" onClick={() => void record()} disabled={busy}>Dicter</Btn>)}
        <Btn type="submit" icon="sparkle" kind="primary" disabled={step !== 'idle' || !text.trim() || !workers.length}>Proposer un avis</Btn>
      </div>
      {error && <p className="form-err" role="alert"><Icon name="alert" size={16} />{error}</p>}
    </form>
  )
}
