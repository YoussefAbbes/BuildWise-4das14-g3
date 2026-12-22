// Icônes : Phosphor (une famille, plusieurs graisses). Version A (BMS) = trait fin, icône active pleine ;
// version B (BuildIQ) = icônes pleines partout. La graisse vient de <IconWeightContext>, posé par l'application.
// Imports directs par icône (dist/icons/*) : évite de traverser les ~1 500 icônes du point d'entrée au build.
import { useContext } from 'react'
import type { Icon as PhIcon, IconWeight } from '@phosphor-icons/react/dist/lib/types'
import { IconWeightContext } from './icon-context'
import { AlarmIcon } from '@phosphor-icons/react/dist/icons/Alarm'
import { ArrowLeftIcon } from '@phosphor-icons/react/dist/icons/ArrowLeft'
import { ArrowRightIcon } from '@phosphor-icons/react/dist/icons/ArrowRight'
import { ArrowUpRightIcon } from '@phosphor-icons/react/dist/icons/ArrowUpRight'
import { BellIcon } from '@phosphor-icons/react/dist/icons/Bell'
import { BriefcaseIcon } from '@phosphor-icons/react/dist/icons/Briefcase'
import { BuildingsIcon } from '@phosphor-icons/react/dist/icons/Buildings'
import { CalendarBlankIcon } from '@phosphor-icons/react/dist/icons/CalendarBlank'
import { CameraIcon } from '@phosphor-icons/react/dist/icons/Camera'
import { CaretDoubleLeftIcon } from '@phosphor-icons/react/dist/icons/CaretDoubleLeft'
import { CaretUpDownIcon } from '@phosphor-icons/react/dist/icons/CaretUpDown'
import { ChartBarIcon } from '@phosphor-icons/react/dist/icons/ChartBar'
import { ChartLineIcon } from '@phosphor-icons/react/dist/icons/ChartLine'
import { CheckIcon } from '@phosphor-icons/react/dist/icons/Check'
import { ClockIcon } from '@phosphor-icons/react/dist/icons/Clock'
import { CubeIcon } from '@phosphor-icons/react/dist/icons/Cube'
import { DotsThreeVerticalIcon } from '@phosphor-icons/react/dist/icons/DotsThreeVertical'
import { DownloadSimpleIcon } from '@phosphor-icons/react/dist/icons/DownloadSimple'
import { EnvelopeIcon } from '@phosphor-icons/react/dist/icons/Envelope'
import { EyeIcon } from '@phosphor-icons/react/dist/icons/Eye'
import { EyeSlashIcon } from '@phosphor-icons/react/dist/icons/EyeSlash'
import { FileIcon } from '@phosphor-icons/react/dist/icons/File'
import { FileTextIcon } from '@phosphor-icons/react/dist/icons/FileText'
import { FolderIcon } from '@phosphor-icons/react/dist/icons/Folder'
import { FunnelIcon } from '@phosphor-icons/react/dist/icons/Funnel'
import { GearIcon } from '@phosphor-icons/react/dist/icons/Gear'
import { GridFourIcon } from '@phosphor-icons/react/dist/icons/GridFour'
import { HammerIcon } from '@phosphor-icons/react/dist/icons/Hammer'
import { HouseIcon } from '@phosphor-icons/react/dist/icons/House'
import { IdentificationBadgeIcon } from '@phosphor-icons/react/dist/icons/IdentificationBadge'
import { InfoIcon } from '@phosphor-icons/react/dist/icons/Info'
import { KanbanIcon } from '@phosphor-icons/react/dist/icons/Kanban'
import { ListBulletsIcon } from '@phosphor-icons/react/dist/icons/ListBullets'
import { ListChecksIcon } from '@phosphor-icons/react/dist/icons/ListChecks'
import { LockIcon } from '@phosphor-icons/react/dist/icons/Lock'
import { MagnifyingGlassIcon } from '@phosphor-icons/react/dist/icons/MagnifyingGlass'
import { MapPinIcon } from '@phosphor-icons/react/dist/icons/MapPin'
import { MicrophoneIcon } from '@phosphor-icons/react/dist/icons/Microphone'
import { MoonIcon } from '@phosphor-icons/react/dist/icons/Moon'
import { PaletteIcon } from '@phosphor-icons/react/dist/icons/Palette'
import { PencilSimpleIcon } from '@phosphor-icons/react/dist/icons/PencilSimple'
import { PhoneIcon } from '@phosphor-icons/react/dist/icons/Phone'
import { PlusIcon } from '@phosphor-icons/react/dist/icons/Plus'
import { QuestionIcon } from '@phosphor-icons/react/dist/icons/Question'
import { RowsIcon } from '@phosphor-icons/react/dist/icons/Rows'
import { SidebarSimpleIcon } from '@phosphor-icons/react/dist/icons/SidebarSimple'
import { SignOutIcon } from '@phosphor-icons/react/dist/icons/SignOut'
import { SparkleIcon } from '@phosphor-icons/react/dist/icons/Sparkle'
import { SquaresFourIcon } from '@phosphor-icons/react/dist/icons/SquaresFour'
import { StackIcon } from '@phosphor-icons/react/dist/icons/Stack'
import { StarIcon } from '@phosphor-icons/react/dist/icons/Star'
import { StopIcon } from '@phosphor-icons/react/dist/icons/Stop'
import { SunIcon } from '@phosphor-icons/react/dist/icons/Sun'
import { TagIcon } from '@phosphor-icons/react/dist/icons/Tag'
import { TrashIcon } from '@phosphor-icons/react/dist/icons/Trash'
import { TruckIcon } from '@phosphor-icons/react/dist/icons/Truck'
import { UploadSimpleIcon } from '@phosphor-icons/react/dist/icons/UploadSimple'
import { UserIcon } from '@phosphor-icons/react/dist/icons/User'
import { UserPlusIcon } from '@phosphor-icons/react/dist/icons/UserPlus'
import { UsersThreeIcon } from '@phosphor-icons/react/dist/icons/UsersThree'
import { WalletIcon } from '@phosphor-icons/react/dist/icons/Wallet'
import { WarehouseIcon } from '@phosphor-icons/react/dist/icons/Warehouse'
import { WarningCircleIcon } from '@phosphor-icons/react/dist/icons/WarningCircle'
import { WarningIcon } from '@phosphor-icons/react/dist/icons/Warning'
import { XIcon } from '@phosphor-icons/react/dist/icons/X'

export { IconWeightContext }

const icons = {
  dashboard: SquaresFourIcon, sites: BuildingsIcon, tasks: ListChecksIcon, budget: WalletIcon, materials: CubeIcon,
  team: UsersThreeIcon, reviews: StarIcon, bell: BellIcon, logout: SignOutIcon,
  mail: EnvelopeIcon, lock: LockIcon, home: HouseIcon, calendar: CalendarBlankIcon, doc: FileTextIcon,
  grid: GridFourIcon, panel: SidebarSimpleIcon, help: QuestionIcon, info: InfoIcon,
  settings: GearIcon, kebab: DotsThreeVerticalIcon, arrowUpRight: ArrowUpRightIcon, chartLine: ChartLineIcon,
  chartBars: ChartBarIcon, download: DownloadSimpleIcon, eye: EyeIcon, eyeOff: EyeSlashIcon, assign: UserPlusIcon, clock: ClockIcon,
  alarm: AlarmIcon, stock: WarehouseIcon, warning: WarningIcon, truck: TruckIcon, search: MagnifyingGlassIcon, alert: WarningCircleIcon,
  user: UserIcon, users: IdentificationBadgeIcon, company: BriefcaseIcon, plus: PlusIcon, check: CheckIcon, close: XIcon,
  filter: FunnelIcon, pin: MapPinIcon, camera: CameraIcon, edit: PencilSimpleIcon, upload: UploadSimpleIcon, file: FileIcon,
  phone: PhoneIcon, arrowLeft: ArrowLeftIcon, arrowRight: ArrowRightIcon, palette: PaletteIcon, sun: SunIcon, moon: MoonIcon,
  layers: StackIcon, list: ListBulletsIcon, cards: RowsIcon, updown: CaretUpDownIcon, collapse: CaretDoubleLeftIcon,
  tool: HammerIcon, tag: TagIcon, folder: FolderIcon, trash: TrashIcon, kanban: KanbanIcon,
  mic: MicrophoneIcon, stop: StopIcon, sparkle: SparkleIcon,
} satisfies Record<string, PhIcon>

export type IconName = keyof typeof icons

export function Icon({ name, size = 18, weight }: { name: IconName; size?: number; weight?: IconWeight }) {
  const ctx = useContext(IconWeightContext)
  const C = icons[name]
  return <C className="icon" size={size} weight={weight ?? ctx} aria-hidden="true" focusable="false" />
}

export { Brand } from '../ui/Brand'
