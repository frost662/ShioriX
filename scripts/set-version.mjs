// Stamps one version into every place the two apps read it from: node scripts/set-version.mjs 1.2.0
import { readFileSync, writeFileSync } from 'node:fs'

const version = process.argv[2] ?? ''
if (!/^\d+\.\d{1,2}\.\d{1,2}$/.test(version)) {
  console.error(`Version must look like 1.2.0 (got "${version}")`)
  process.exit(1)
}

function stamp(file, pattern) {
  const before = readFileSync(file, 'utf8')
  if (!pattern.test(before)) throw new Error(`No version found in ${file}`)
  writeFileSync(file, before.replace(pattern, `$1${version}$2`))
}

stamp('package.json', /("version":\s*")[^"]*(")/)
stamp('src-tauri/tauri.conf.json', /("version":\s*")[^"]*(")/)
stamp('src-tauri/Cargo.toml', /(^version\s*=\s*")[^"]*(")/m)
stamp('src-tauri/Cargo.lock', /(name = "shiorix"\r?\nversion = ")[^"]*(")/)
stamp('android-app/android/app/build.gradle.kts', /(versionName\s*=\s*")[^"]*(")/)
