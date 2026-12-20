// Stand-in for gt-react (General Translation) until it is installed. Same names and call shape, so the swap is the import line:
//   const gt = useGT()
//   gt('Hi {name}, how can I help you?', { name })
// Rules that keep the swap mechanical (GT's compiler extracts the strings from the source):
//   - the first argument is always a static string literal, written in English (the source language);
//   - anything that varies goes in the second argument, never string concatenation, never a template literal;
//   - no sentence is assembled from pieces, and nothing assumes word order, text length or left-to-right.
// ponytail: three test locales and a lookup table; gt-react replaces this file, addTranslations() calls then go away.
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

/**
 * For texts written by the user or the model. French puts a space before : ; ! ? % » and after «, and they arrive as plain
 * spaces, so the sign can land alone at the start of a line. Makes those spaces unbreakable; changes nothing in other languages.
 */
export const glue = (text: string) => text.replace(/(\S) (?=[;!?%»]|:(?!-))/g, '$1\u00a0').replace(/« /g, '«\u00a0')
