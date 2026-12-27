// Copies Mozilla's Bergamot translator (MPL-2.0) into static/bergamot so it is served as-is.
// It must not go through Vite's bundler: the package finds its worker and WebAssembly files relative to its own URL.
import { cp, mkdir, rm } from 'node:fs/promises'
import { fileURLToPath } from 'node:url'

const root = fileURLToPath(new URL('..', import.meta.url))
const from = `${root}node_modules/@browsermt/bergamot-translator`
const to = `${root}static/bergamot`

await rm(to, { recursive: true, force: true })
await mkdir(to, { recursive: true })
await cp(`${from}/translator.js`, `${to}/translator.js`)
await cp(`${from}/worker`, `${to}/worker`, { recursive: true })
console.log('Bergamot copied to static/bergamot')
