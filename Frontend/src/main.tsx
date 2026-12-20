import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './styles/tokens.css'
import './styles/tailwind.css'
import './ui/kit.css'
import './shell/shell.css'
import './shell/v3.css'
import './shell/v4.css'
import './ui/toggle.css'
import App from './App'

createRoot(document.getElementById('root')!).render(<StrictMode><App /></StrictMode>)
