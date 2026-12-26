// cn : alias shadcn (components.json -> utils). Concatène les classes retenues.
export const cn = (...classes: (string | false | null | undefined)[]) => classes.filter(Boolean).join(' ')
