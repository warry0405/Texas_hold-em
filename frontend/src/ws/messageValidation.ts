import Ajv2020 from 'ajv/dist/2020'
import addFormats from 'ajv-formats'
import schema from '../contracts/generated/runtime.schema.json'
import type { ServerMessage } from '../contracts/generated/contracts'

// Conditional branches intentionally omit type/required where the parent supplies them.
// Keep all strict validation except these two annotation warnings; never coerce or remove fields.
const ajv = new Ajv2020({
  strict: true,
  strictTypes: false,
  strictRequired: false,
  allErrors: true,
})
addFormats(ajv)
ajv.addSchema(schema, 'river')
const server = ajv.compile({ $ref: 'river#/$defs/ServerMessage' })
const models = new Map<string, ReturnType<typeof ajv.compile>>()
export function isServerMessage(value: unknown): value is ServerMessage {
  return server(value)
}
export function validateModel(name: string, value: unknown): boolean {
  let validator = models.get(name)
  if (!validator) {
    validator = ajv.compile({ $ref: `river#/$defs/${name}` })
    models.set(name, validator)
  }
  return validator(value) === true
}
