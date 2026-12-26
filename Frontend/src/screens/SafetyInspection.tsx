import { useEffect, useId, useMemo, useState, type ChangeEvent, type FormEvent } from 'react'
import { endpoints } from '../config'
import { api } from '../api/http'
import { useMock } from '../mock/store'
import { phases, projects, TODAY } from '../mock/data'
import type { Project } from '../mock/data'
import { Block, Btn, EmptyState, Page } from '../ui/kit'
import { PxSelect } from '../components/ui/px-select'
import { DatePicker } from '../ui/DatePicker'
import { Icon } from './Icons'
import './SafetyInspection.css'

type PpeStatus = 'PRESENT' | 'MISSING' | 'UNCERTAIN'
type Severity = 'LOW' | 'MEDIUM' | 'HIGH'
interface PersonFinding { helmet: PpeStatus; vest: PpeStatus; evidence: string }
interface HazardFinding { label: string; severity: Severity; evidence: string }
interface SafetyInspection {
  summary: string
  people: PersonFinding[]
  hazards: HazardFinding[]
  uncertainties: string[]
  model: string
  manualReviewRequired: boolean
  safetyNotice: string
}

const TWO = { ['--cols' as string]: 2 }
const MAX_IMAGE_BYTES = 5 * 1024 * 1024
const ppeOptions = [{ value: 'PRESENT', label: 'Visible' }, { value: 'MISSING', label: 'Semble absent' }, { value: 'UNCERTAIN', label: 'À vérifier' }]
const severityOptions = [{ value: 'LOW', label: 'Faible' }, { value: 'MEDIUM', label: 'Modérée' }, { value: 'HIGH', label: 'Élevée' }]
const activeProjects = () => projects.filter((project) => project.status !== 'DONE' && project.status !== 'CANCELLED')
const localDate = () => new Date().toLocaleDateString('sv')
const frenchDate = (date: string) => date ? date.split('-').reverse().join('/') : ''

/** Photo de téléphone : remise à l'endroit et ramenée à 1600 px. Illisible par le navigateur : envoyée telle quelle. */
async function light(photo: File): Promise<File> {
  try {
    const image = await createImageBitmap(photo, { imageOrientation: 'from-image' }), scale = Math.min(1, 1600 / Math.max(image.width, image.height))
    const canvas = Object.assign(document.createElement('canvas'), { width: Math.round(image.width * scale), height: Math.round(image.height * scale) })
    canvas.getContext('2d')!.drawImage(image, 0, 0, canvas.width, canvas.height)
    const blob = await new Promise<Blob | null>((done) => canvas.toBlob(done, 'image/jpeg', 0.9))
    return blob ? new File([blob], 'photo.jpg', { type: 'image/jpeg' }) : photo
  } catch { return photo }
}

export function SafetyInspectionPage() {
  const { save, toast } = useMock()
  const id = useId()
  const [file, setFile] = useState<File | null>(null)
  const [preview, setPreview] = useState('')
  const [result, setResult] = useState<SafetyInspection | null>(null)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [projectId, setProjectId] = useState('')
  const [phaseId, setPhaseId] = useState('')
  const [inspectionDate, setInspectionDate] = useState(localDate)
  const [plannedEnd, setPlannedEnd] = useState(localDate)
  const [taskName, setTaskName] = useState('')
  const [verified, setVerified] = useState(false)
  const [createdTaskId, setCreatedTaskId] = useState('')

  const projectOptions = useMemo(() => activeProjects().map((project): [string, string] => [project.id, project.name]), [projects.length])
  const phaseOptions = useMemo(
    () => phases.filter((phase) => phase.projectId === projectId).map((phase): [string, string] => [phase.id, phase.name]),
    [projectId, phases.length],
  )

  useEffect(() => {
    if (!projectId && projectOptions.length) setProjectId(projectOptions[0][0])
  }, [projectId, projectOptions])

  useEffect(() => {
    if (!phaseOptions.some(([id]) => id === phaseId)) setPhaseId(phaseOptions[0]?.[0] ?? '')
  }, [phaseId, phaseOptions])

  useEffect(() => {
    if (!file) {
      setPreview('')
      return
    }
    const url = URL.createObjectURL(file)
    setPreview(url)
    return () => URL.revokeObjectURL(url)
  }, [file])

  function invalidateResult() {
    setResult(null)
    setVerified(false)
    setCreatedTaskId('')
  }

  function chooseProject(id: string) {
    setProjectId(id)
    setPhaseId(phases.find((phase) => phase.projectId === id)?.id ?? '')
    invalidateResult()
  }

  async function chooseImage(event: ChangeEvent<HTMLInputElement>) {
    const selected = event.currentTarget.files?.[0] ?? null
    event.currentTarget.value = ''
    invalidateResult()
    setError('')
    if (!selected) {
      setFile(null)
      return
    }
    if (!['image/jpeg', 'image/png'].includes(selected.type)) {
      setFile(null)
      setError('Choisissez une photo au format JPEG ou PNG.')
      return
    }
    const photo = await light(selected)
    if (photo.size > MAX_IMAGE_BYTES) {
      setFile(null)
      setError('La photo dépasse la limite de 5 Mo.')
      return
    }
    setFile(photo)
  }

  async function analyze(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!file || busy || !projectId || !inspectionDate) return
    setBusy(true)
    setError('')
    invalidateResult()
    const body = new FormData()
    body.append('file', file)
    try {
      const inspection = await api<SafetyInspection>('POST', endpoints.safetyInspection, body)
      setResult(inspection)
      const hasPpeToReview = inspection.people.some((person) => person.helmet !== 'PRESENT' || person.vest !== 'PRESENT')
      const firstIssue = inspection.hazards[0]?.label
        ?? (hasPpeToReview ? 'Vérifier les équipements de protection' : 'Vérifier la zone inspectée')
      setTaskName(firstIssue)
      setPlannedEnd(inspectionDate)
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'L’analyse a échoué. Réessayez dans un instant.')
    } finally {
      setBusy(false)
    }
  }

  function updatePerson(index: number, patch: Partial<PersonFinding>) {
    setResult((current) => current && ({
      ...current,
      people: current.people.map((person, i) => i === index ? { ...person, ...patch } : person),
    }))
    setVerified(false)
  }

  function updateHazard(index: number, patch: Partial<HazardFinding>) {
    const previousLabel = result?.hazards[index]?.label
    setResult((current) => current && ({
      ...current,
      hazards: current.hazards.map((hazard, i) => i === index ? { ...hazard, ...patch } : hazard),
    }))
    if (index === 0 && previousLabel && taskName === previousLabel && patch.label !== undefined) setTaskName(patch.label)
    setVerified(false)
  }

  function removeHazard(index: number) {
    setResult((current) => current && ({
      ...current,
      hazards: current.hazards.filter((_, i) => i !== index),
    }))
    setVerified(false)
  }

  function addHazard() {
    setResult((current) => current && ({
      ...current,
      hazards: [...current.hazards, { label: '', severity: 'MEDIUM', evidence: '' }],
    }))
    setVerified(false)
  }

  async function createFollowUp(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!result || !verified || !projectId || !phaseId || !taskName.trim() || !plannedEnd || busy) return
    setBusy(true)
    setError('')
    try {
      const name = `Sécurité ${frenchDate(inspectionDate)} — ${taskName.trim()}`
      const id = await save('task', { phaseId, name, plannedEnd, requiredSkill: '' })
      setCreatedTaskId(id)
      toast('Tâche de suivi créée dans le planning du chantier.')
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'La tâche de suivi n’a pas pu être créée.')
    } finally {
      setBusy(false)
    }
  }

  function changeInspectionDate(date: string) {
    setInspectionDate(date)
    invalidateResult()
  }

  return (
    <Page title="Inspection visuelle de sécurité" wide>
      <Block title="Préparer l’inspection" info="La photo n’est pas conservée.">
        <form onSubmit={analyze} className="safety-form">
          <div className="form" style={TWO}>
            <PxSelect label="Chantier" value={projectId} options={projectOptions.map(([value, label]) => ({ value, label }))} onValueChange={chooseProject} />
            <div className="lbl">
              <span>Date de l’inspection</span>
              <DatePicker label="Date de l’inspection" value={inspectionDate} max={localDate()} onChange={changeInspectionDate} required />
            </div>
          </div>
          {projectOptions.length === 0 && <p className="muted">Aucun chantier en cours n’est disponible pour votre compte.</p>}
          {preview && <img className="safety-preview" src={preview} alt="Aperçu de la photo sélectionnée" />}
          {error && <p className="form-err" role="alert"><Icon name="warning" size={16} weight="fill" />{error}</p>}
          <div className="form-foot">
            <label className="b b-soft file-add" htmlFor={`${id}-photo`}>
              <Icon name="upload" size={16} />{file ? 'Changer de photo' : 'Choisir une photo'}
              <input id={`${id}-photo`} type="file" className="sr-only" accept="image/jpeg,image/png" onChange={chooseImage} />
            </label>
            <Btn type="submit" kind="primary" icon="camera" disabled={!file || !projectId || busy}>
              {busy ? 'Analyse en cours…' : 'Analyser la photo'}
            </Btn>
          </div>
        </form>
      </Block>

      {result && (
        <Block title="Résultat à vérifier" info={`Analyse indicative · ${result.model}`}>
          <p className="safety-association">
            <strong>Chantier :</strong> {projects.find((project: Project) => project.id === projectId)?.name ?? '—'}
            <span><strong>Date :</strong> {frenchDate(inspectionDate)}</span>
          </p>
          <div className="form" style={TWO}>
            <label className="span-all">
              <span>Résumé</span>
              <textarea value={result.summary} rows={3} onChange={(event) => { setResult({ ...result, summary: event.target.value }); setVerified(false) }} />
            </label>
          </div>

          <section className="safety-section">
            <h3 className="detail-h">Équipements de protection</h3>
            {result.people.length > 0 ? (
              <div className="safety-findings">
                {result.people.map((person, index) => (
                  <article className="safety-person" key={index}>
                    <h4>Personne observée {index + 1}</h4>
                    <div className="form" style={TWO}>
                      <PxSelect label="Casque" value={person.helmet} options={ppeOptions} onValueChange={(value) => updatePerson(index, { helmet: value as PpeStatus })} />
                      <PxSelect label="Gilet" value={person.vest} options={ppeOptions} onValueChange={(value) => updatePerson(index, { vest: value as PpeStatus })} />
                      <label className="span-all">
                        <span>Éléments observés</span>
                        <textarea value={person.evidence} rows={3} onChange={(event) => updatePerson(index, { evidence: event.target.value })} />
                      </label>
                    </div>
                  </article>
                ))}
              </div>
            ) : <EmptyState text="Personne n’a pu être évalué sur cette photo." />}
          </section>

          <section className="safety-section">
            <div className="safety-section-head">
              <h3 className="detail-h">Dangers</h3>
              <Btn small icon="plus" onClick={addHazard}>Ajouter un constat</Btn>
            </div>
            {result.hazards.length > 0 ? (
              <div className="safety-hazards">
                {result.hazards.map((hazard, index) => (
                  <article className="safety-hazard" key={index}>
                    <div className="safety-hazard-head">
                      <strong>Constat {index + 1}</strong>
                      <Btn small icon="trash" label={`Supprimer le constat ${index + 1}`} onClick={() => removeHazard(index)} />
                    </div>
                    <div className="form" style={TWO}>
                      <label>
                        <span>Danger</span>
                        <input value={hazard.label} onChange={(event) => updateHazard(index, { label: event.target.value })} required />
                      </label>
                      <PxSelect label="Priorité" value={hazard.severity} options={severityOptions} onValueChange={(value) => updateHazard(index, { severity: value as Severity })} />
                      <label className="span-all">
                        <span>Éléments observés</span>
                        <textarea value={hazard.evidence} rows={3} onChange={(event) => updateHazard(index, { evidence: event.target.value })} />
                      </label>
                    </div>
                  </article>
                ))}
              </div>
            ) : <p className="muted">Aucun danger relevé.</p>}
          </section>

          <section className="safety-section">
            <div className="safety-section-head">
              <h3 className="detail-h">Points à vérifier sur place</h3>
              <Btn small icon="plus" onClick={() => { setResult({ ...result, uncertainties: [...result.uncertainties, ''] }); setVerified(false) }}>Ajouter un point</Btn>
            </div>
            {result.uncertainties.length > 0 ? (
              <ul className="safety-uncertainties form">
                {result.uncertainties.map((item, index) => (
                  <li key={index}>
                    <input
                      aria-label={`Point à vérifier ${index + 1}`}
                      value={item}
                      onChange={(event) => {
                        setResult({ ...result, uncertainties: result.uncertainties.map((value, i) => i === index ? event.target.value : value) })
                        setVerified(false)
                      }}
                    />
                    <Btn
                      small icon="trash" label={`Supprimer le point à vérifier ${index + 1}`}
                      onClick={() => { setResult({ ...result, uncertainties: result.uncertainties.filter((_, i) => i !== index) }); setVerified(false) }}
                    />
                  </li>
                ))}
              </ul>
            ) : <p className="muted">Aucun point à vérifier.</p>}
          </section>

          <label className="safety-confirm">
            <input type="checkbox" checked={verified} onChange={(event) => setVerified(event.target.checked)} />
            <span>J’ai vérifié ces observations sur le chantier.</span>
          </label>

          <form onSubmit={createFollowUp} className="safety-followup">
            <h3 className="detail-h">Tâche de suivi</h3>
            <div className="form" style={{ ['--cols' as string]: 3 }}>
              {phaseOptions.length > 0 && <PxSelect label="Phase" value={phaseId} options={phaseOptions.map(([value, label]) => ({ value, label }))} onValueChange={setPhaseId} />}
              <label>
                <span>Constat à traiter</span>
                <input value={taskName} onChange={(event) => setTaskName(event.target.value)} required maxLength={160} />
              </label>
              <div className="lbl">
                <span>Échéance</span>
                <DatePicker label="Échéance" value={plannedEnd} min={TODAY} onChange={setPlannedEnd} required />
              </div>
            </div>
            {!phaseOptions.length && <p className="field-err">Ce chantier n’a pas encore de phase : ajoutez-en une dans sa fiche.</p>}
            {createdTaskId && <p className="safety-success" role="status">La tâche est enregistrée dans le planning du chantier.</p>}
            <div className="form-foot">
              <Btn type="submit" kind="primary" icon="check" disabled={!verified || !phaseId || !taskName.trim() || !plannedEnd || busy}>
                {busy ? 'Enregistrement…' : 'Créer la tâche de suivi'}
              </Btn>
              {createdTaskId && <Btn to={`/taches/${createdTaskId}`} icon="arrowRight">Voir la tâche</Btn>}
            </div>
          </form>
        </Block>
      )}
    </Page>
  )
}
