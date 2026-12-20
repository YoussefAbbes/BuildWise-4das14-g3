// cn : alias shadcn (components.json -> utils). Concatène les classes retenues.
// ponytail: pas de tailwind-merge ; si un composant reçoit une classe Tailwind qui en contredit une des siennes, ajouter clsx + tailwind-merge.
export const cn = (...classes: (string | false | null | undefined)[]) => classes.filter(Boolean).join(' ')
