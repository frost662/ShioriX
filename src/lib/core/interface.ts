// Applies the user's interface choices on top of whichever theme is active.
const ACCENTS: [string, string, string][] = [
  ['--accent',        '100%', 'var(--bg-base)'],
  ['--accent-dim',    '40%',  'var(--bg-base)'],
  ['--accent-muted',  '22%',  'var(--bg-base)'],
  ['--accent-fg',     '60%',  'var(--text-primary)'],
  ['--accent-bright', '82%',  'var(--text-primary)'],
]

export interface InterfaceChoices {
  textScale:   number
  cornerScale: number
  uiFont:      string
  accentColor: string
}

export function applyInterface({ textScale, cornerScale, uiFont, accentColor }: InterfaceChoices) {
  const root = document.documentElement.style
  root.setProperty('--text-scale', String(textScale))
  root.setProperty('--radius-scale', String(cornerScale))

  for (const name of ['--font-sans', '--font-ui']) {
    if (uiFont) root.setProperty(name, `${JSON.stringify(uiFont)}, system-ui, sans-serif`)
    else root.removeProperty(name)
  }

  // Set on body, where the theme variables live, so this wins over the theme.
  const body = document.body.style
  for (const [name, amount, base] of ACCENTS) {
    if (accentColor) body.setProperty(name, `color-mix(in srgb, ${accentColor} ${amount}, ${base})`)
    else body.removeProperty(name)
  }
}
