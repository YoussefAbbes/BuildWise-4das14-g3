/// <reference types="vite/client" />
// Variables de .env (voir ce fichier) : les seules que le code lit, et seulement dans src/config.ts.
interface ImportMetaEnv { readonly VITE_API_BASE?: string; readonly VITE_DEMO?: string; readonly VITE_MAP_TILES?: string; readonly VITE_MAP_CREDIT?: string; readonly VITE_MAP_TILES_ALT?: string; readonly VITE_MAP_CREDIT_ALT?: string }
