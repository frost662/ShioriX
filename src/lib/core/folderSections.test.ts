import { test } from 'node:test'
import assert from 'node:assert/strict'
import { folderInSection, folderAccepts } from './folderSections.ts'

const manga = { contentType: 'MANGA' }

test('an assigned folder shows only in its sections', () => {
  const f = { contentTypes: ['ANIME' as const] }
  assert.equal(folderInSection(f, [manga], 'ANIME', true), true)
  assert.equal(folderInSection(f, [manga], 'MANGA', true), false)
})

test('an unassigned folder follows its titles', () => {
  assert.equal(folderInSection({}, [manga], 'MANGA', true), true)
  assert.equal(folderInSection({}, [manga], 'ANIME', true), false)
  assert.equal(folderInSection({}, [], 'MANGA', true), false)
  assert.equal(folderInSection({}, [], 'MANGA', false), true)
})

test('titles only go into folders of their own kind', () => {
  assert.equal(folderAccepts({}, [], 'ANIME', true), true)
  assert.equal(folderAccepts({}, [manga], 'ANIME', true), false)
  assert.equal(folderAccepts({}, [manga], 'ANIME', false), true)
})
