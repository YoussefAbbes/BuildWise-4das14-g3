// cn : alias shadcn (components.json -> utils). Concatène les classes retenues.
// ponytail: pas de tailwind-merge ; à ajouter avec clsx si une classe passée en contredit une du composant.
export const cn = (...classes: (string | false | null | undefined)[]) => classes.filter(Boolean).join(' ')
