// Prints one version's section of CHANGELOG.md: node scripts/release-notes.mjs 1.2.2
import { readFileSync } from 'node:fs'

const version = process.argv[2]
const lines = readFileSync('CHANGELOG.md', 'utf8').split(/\r?\n/)
const start = lines.indexOf(`## ${version}`)
const rest = start < 0 ? [] : lines.slice(start + 1)
const end = rest.findIndex(l => l.startsWith('## '))
const notes = rest.slice(0, end < 0 ? rest.length : end).join('\n').trim()
if (!notes) {
  console.error(`CHANGELOG.md has no notes under "## ${version}"`)
  process.exit(1)
}
console.log(notes)
