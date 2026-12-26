// Écran du parcours → composant de page (chargé à la demande, préchargé au survol / focus du menu).
import { lazy, type ReactNode } from 'react'
import type { ScreenId } from '../mock/flow'

const loadDashboard = () => import('./Dashboard')
const loadProjects = () => import('./Projects')
const loadTasks = () => import('./Tasks')
const loadPlanning = () => import('./Planning')
const loadTeam = () => import('./Team')
const loadSafetyInspection = () => import('./SafetyInspection')
const loadMaterials = () => import('./Materials')
const loadBudget = () => import('./Budget')
const loadSearch = () => import('./Search')
const loadAccount = () => import('./Account')
const loadSettings = () => import('./Settings')
const loadErrorPage = () => import('../ui/ErrorPage')

const Dashboard = lazy(loadDashboard)
const ProjectsPage = lazy(() => loadProjects().then((m) => ({ default: m.ProjectsPage })))
const ProjectWizard = lazy(() => loadProjects().then((m) => ({ default: m.ProjectWizard })))
const ProjectPage = lazy(() => loadProjects().then((m) => ({ default: m.ProjectPage })))
const TasksPage = lazy(() => loadTasks().then((m) => ({ default: m.TasksPage })))
const PlanningPage = lazy(() => loadPlanning().then((m) => ({ default: m.PlanningPage })))
const WorkersPage = lazy(() => loadTeam().then((m) => ({ default: m.WorkersPage })))
const WorkerPage = lazy(() => loadTeam().then((m) => ({ default: m.WorkerPage })))
const AssignmentsPage = lazy(() => loadTeam().then((m) => ({ default: m.AssignmentsPage })))
const SafetyInspectionPage = lazy(() => loadSafetyInspection().then((m) => ({ default: m.SafetyInspectionPage })))
const TimesheetsPage = lazy(() => loadTeam().then((m) => ({ default: m.TimesheetsPage })))
const ReviewsPage = lazy(() => loadTeam().then((m) => ({ default: m.ReviewsPage })))
const CatalogPage = lazy(() => loadMaterials().then((m) => ({ default: m.CatalogPage })))
const StockPage = lazy(() => loadMaterials().then((m) => ({ default: m.StockPage })))
const ShortagesPage = lazy(() => loadMaterials().then((m) => ({ default: m.ShortagesPage })))
const OrdersPage = lazy(() => loadMaterials().then((m) => ({ default: m.OrdersPage })))
const BudgetPage = lazy(() => loadBudget().then((m) => ({ default: m.BudgetPage })))
const SearchPage = lazy(() => loadSearch().then((m) => ({ default: m.SearchPage })))
const AlertsPage = lazy(() => loadSearch().then((m) => ({ default: m.AlertsPage })))
const ProfilePage = lazy(() => loadAccount().then((m) => ({ default: m.ProfilePage })))
const UsersPage = lazy(() => loadAccount().then((m) => ({ default: m.UsersPage })))
const CompaniesPage = lazy(() => loadAccount().then((m) => ({ default: m.CompaniesPage })))
const SettingsPage = lazy(() => loadSettings().then((m) => ({ default: m.SettingsPage })))
const AssistantAdminPage = lazy(() => loadSettings().then((m) => ({ default: m.AssistantAdminPage })))
const ErrorPage = lazy(() => loadErrorPage().then((m) => ({ default: m.ErrorPage })))

const preloaders: Record<ScreenId, () => Promise<unknown>> = {
  dashboard: loadDashboard,
  projects: loadProjects,
  projectNew: loadProjects,
  project: loadProjects,
  tasks: loadTasks,
  task: loadTasks,
  workers: loadTeam,
  worker: loadTeam,
  assignments: loadTeam,
  safety: loadSafetyInspection,
  timesheets: loadTeam,
  reviews: loadTeam,
  catalog: loadMaterials,
  stock: loadMaterials,
  shortages: loadMaterials,
  orders: loadMaterials,
  budget: loadBudget,
  search: loadSearch,
  alerts: loadSearch,
  profile: loadAccount,
  settings: loadSettings,
  assistantAdmin: loadSettings,
  users: loadAccount,
  companies: loadAccount,
  planning: loadPlanning,
  help: loadErrorPage,
}

export function preloadRoute(id?: ScreenId) {
  if (id) void preloaders[id]()
}

type P = Record<string, string>
export const routes: Record<ScreenId, (p: P) => ReactNode> = {
  dashboard: () => <Dashboard />,
  projects: () => <ProjectsPage />,
  projectNew: () => <ProjectWizard />,
  project: (p) => <ProjectPage key={p.id} id={p.id} />,
  tasks: () => <TasksPage />,
  task: (p) => <TasksPage openId={p.id} />, // panneau superposé à la liste
  workers: () => <WorkersPage />,
  worker: (p) => <WorkerPage key={p.id} id={p.id} />,
  assignments: () => <AssignmentsPage />,
  safety: () => <SafetyInspectionPage />,
  timesheets: () => <TimesheetsPage />,
  reviews: () => <ReviewsPage />,
  catalog: () => <CatalogPage />,
  stock: () => <StockPage />,
  shortages: () => <ShortagesPage />,
  orders: () => <OrdersPage />,
  budget: () => <BudgetPage />,
  search: () => <SearchPage />,
  alerts: () => <AlertsPage />,
  profile: () => <ProfilePage />,
  settings: () => <SettingsPage />,
  assistantAdmin: () => <AssistantAdminPage />,
  users: () => <UsersPage />,
  companies: () => <CompaniesPage />,
  planning: () => <PlanningPage />,
  help: () => <div className="err-wrap"><ErrorPage kind="coming-soon" /></div>,
}
