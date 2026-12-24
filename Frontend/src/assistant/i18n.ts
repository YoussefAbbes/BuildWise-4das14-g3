// Stand-in for gt-react, same call shape: the first argument of gt() is always a static English literal, what varies goes in the second.
// ponytail: three test locales and a lookup table; gt-react replaces this file and the addTranslations() calls.
import { createContext, useContext } from 'react'

export type Locale = 'en' | 'fr' | 'ar'
const tables: Partial<Record<Locale, Record<string, string>>> = {}

/** Workbench only: the test translations of one area (fr = the app's language today, ar = right-to-left check). */
export function addTranslations(locale: Locale, table: Record<string, string>) {
  tables[locale] = { ...tables[locale], ...table }
}

export const LocaleContext = createContext<Locale>('fr')
export const useLocale = () => useContext(LocaleContext)
export const useLocaleDirection = (): 'ltr' | 'rtl' => (useLocale() === 'ar' ? 'rtl' : 'ltr')

export function useGT() {
  const locale = useLocale()
  return (content: string, vars: Record<string, string | number> = {}) =>
    (tables[locale]?.[content] ?? content).replace(/\{(\w+)\}/g, (whole, key: string) => (key in vars ? String(vars[key]) : whole))
}

/** Makes the spaces French puts before : ; ! ? % » and after « unbreakable, so the sign never starts a line alone.
 *  For texts written by the user or the model; other languages are unchanged. */
export const glue = (text: string) => text.replace(/(\S) (?=[;!?%»]|:(?!-))/g, '$1\u00a0').replace(/« /g, '«\u00a0')
