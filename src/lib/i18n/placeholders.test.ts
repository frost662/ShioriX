import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readdirSync, readFileSync } from 'node:fs'

// `t` only fills {{name}}; a single-brace {name} would reach the screen as written.
test('locale placeholders use double braces', () => {
  const dir = new URL('./locales/', import.meta.url)
  for (const file of readdirSync(dir)) {
    const bad = readFileSync(new URL(file, dir), 'utf8').match(/(?<!\{)\{\w+\}(?!\})/g)
    assert.equal(bad, null, `${file}: ${bad}`)
  }
})
