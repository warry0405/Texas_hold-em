import { readFile, writeFile, mkdir, mkdtemp, rm } from 'node:fs/promises'
import { fileURLToPath } from 'node:url'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { compile } from 'json-schema-to-typescript'

const base = new URL('../../docs/contracts/', import.meta.url)
const sources = ['models.schema.json', 'websocket.schema.json', 'demo.schema.json']
const defs = {}
function localRefs(value) {
  if (Array.isArray(value)) return value.map(localRefs)
  if (value && typeof value === 'object')
    return Object.fromEntries(
      Object.entries(value).map(([key, val]) => [
        key,
        key === '$ref' && typeof val === 'string'
          ? val.replace(/^(models|websocket|demo)\.schema\.json/, '')
          : localRefs(val),
      ]),
    )
  return value
}
for (const source of sources) {
  const schema = JSON.parse(await readFile(new URL(source, base), 'utf8'))
  for (const [key, value] of Object.entries(localRefs(schema.$defs))) {
    if (key in defs) throw new Error(`Duplicate schema definition: ${key}`)
    defs[key] = value
  }
}
// Keep the original conditional schemas for runtime validation; TS cannot encode all JSON Schema conditions.
const schema = {
  $schema: 'https://json-schema.org/draft/2020-12/schema',
  $defs: defs,
  $ref: '#/$defs/ServerMessage',
}
const types = await compile(
  { $defs: structuredClone(defs), type: 'object', properties: {}, additionalProperties: false },
  'ContractBundle',
  {
    unknownAny: true,
    unreachableDefinitions: true,
    ignoreMinAndMaxItems: true,
    bannerComment:
      '/* Generated from docs/contracts schemas. Do not edit. Runtime Schema retains conditional constraints and array bounds. */',
    style: { singleQuote: true, semi: false },
  },
)
const outputs = [
  ['../src/contracts/generated/contracts.ts', types],
  ['../src/contracts/generated/runtime.schema.json', JSON.stringify(schema, null, 2) + '\n'],
]
const check = process.argv.includes('--check')
const temporary = check ? await mkdtemp(join(tmpdir(), 'river-contracts-')) : null
try {
  for (const [index, [relative, output]] of outputs.entries()) {
    const target = new URL(relative, import.meta.url)
    if (temporary) {
      const regenerated = join(temporary, String(index))
      await writeFile(regenerated, output, 'utf8')
      if ((await readFile(target, 'utf8')) !== (await readFile(regenerated, 'utf8')))
        throw new Error(`Contract drift: ${fileURLToPath(target)}`)
    } else {
      await mkdir(new URL('.', target), { recursive: true })
      await writeFile(target, output, 'utf8')
    }
  }
} finally {
  if (temporary) await rm(temporary, { recursive: true })
}
console.log(
  process.argv.includes('--check')
    ? 'Generated contracts match source schemas.'
    : 'Generated TypeScript and runtime Schema from ' + sources.join(', '),
)
