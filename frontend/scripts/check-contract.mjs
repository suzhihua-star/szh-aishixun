#!/usr/bin/env node
/**
 * 契约同步检查（T059）。
 *
 * 后端契约以 docs/api/contract.json 为准；本脚本解析 frontend/src/types/api.ts，
 * 逐字段比对字段名、可空性与类型类别。任何差异都以非 0 退出码阻断合并。
 *
 * 用法：node scripts/check-contract.mjs [--verbose]
 */
import { readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const here = dirname(fileURLToPath(import.meta.url))
const repoRoot = resolve(here, '..', '..')
const contractPath = resolve(repoRoot, 'docs/api/contract.json')
const typesPath = resolve(repoRoot, 'frontend/src/types/api.ts')

const verbose = process.argv.includes('--verbose')

function parseInterfaces(source) {
  const interfaces = new Map()
  const re = /export interface\s+(\w+)(?:<[^>]*>)?\s*\{([\s\S]*?)\n\}/g
  let match
  while ((match = re.exec(source)) !== null) {
    const [, name, body] = match
    const fields = new Map()
    for (const rawLine of body.split('\n')) {
      const line = rawLine.trim()
      if (!line || line.startsWith('//') || line.startsWith('*') || line.startsWith('/*')) continue
      const field = /^(\w+)(\?)?\s*:\s*(.+)$/.exec(line)
      if (!field) continue
      fields.set(field[1], { optional: field[2] === '?', type: field[3].trim() })
    }
    interfaces.set(name, fields)
  }
  return interfaces
}

function parseAliases(source) {
  const aliases = new Map()
  const re = /export type\s+(\w+)\s*=\s*([^\n]+)/g
  let match
  while ((match = re.exec(source)) !== null) {
    aliases.set(match[1], match[2].trim())
  }
  return aliases
}

function categoryOf(type, aliases) {
  const trimmed = type.trim()
  if (aliases.has(trimmed)) return categoryOf(aliases.get(trimmed), aliases)
  if (trimmed.endsWith('[]') || trimmed.startsWith('Array<')) return 'array'
  if (trimmed.includes('null')) return 'nullable'
  if (/^'[^']*'(\s*\|\s*'[^']*')*$/.test(trimmed)) return 'string'
  if (/\bnumber\b/.test(trimmed)) return 'number'
  if (/\bstring\b/.test(trimmed)) return 'string'
  if (/\bboolean\b/.test(trimmed)) return 'boolean'
  return 'object'
}

function main() {
  const contract = JSON.parse(readFileSync(contractPath, 'utf8'))
  const tsSource = readFileSync(typesPath, 'utf8')
  const interfaces = parseInterfaces(tsSource)
  const aliases = parseAliases(tsSource)
  const problems = []

  for (const [dtoName, dto] of Object.entries(contract.dtos)) {
    const tsFields = interfaces.get(dtoName)
    if (!tsFields) {
      problems.push(`${dtoName}：前端类型文件缺少该接口`)
      continue
    }
    const contractFields = Object.keys(dto.fields)
    for (const [fieldName, spec] of Object.entries(dto.fields)) {
      const tsField = tsFields.get(fieldName)
      if (!tsField) {
        problems.push(`${dtoName}.${fieldName}：契约有该字段，前端类型缺失`)
        continue
      }
      if (!spec.nullable && tsField.optional) {
        problems.push(`${dtoName}.${fieldName}：契约要求必填，前端却声明为可选`)
      }
      if (!spec.nullable && /\bnull\b/.test(tsField.type)) {
        problems.push(`${dtoName}.${fieldName}：契约要求非空，前端类型允许 null`)
      }
      const expected = spec.type
      if (expected && expected !== 'object') {
        const actual = categoryOf(tsField.type, aliases)
        const ok = expected === 'array'
          ? actual === 'array'
          : expected === 'number' || expected === 'string' || expected === 'boolean'
            ? actual === expected || actual === 'nullable'
            : true
        if (!ok) {
          problems.push(`${dtoName}.${fieldName}：契约类型 ${expected}，前端为 ${tsField.type}`)
        }
      }
      if (verbose) console.log(`ok ${dtoName}.${fieldName}`)
    }
    for (const extra of tsFields.keys()) {
      if (!contractFields.includes(extra)) {
        problems.push(`${dtoName}.${extra}：前端类型多出契约未声明的字段`)
      }
    }
  }

  if (problems.length > 0) {
    console.error(`契约不一致 ${problems.length} 处：`)
    for (const problem of problems) console.error(` - ${problem}`)
    console.error('请同步 docs/api/contract.json 与 frontend/src/types/api.ts（T059）。')
    process.exitCode = 1
    return
  }
  console.log(`契约一致：${Object.keys(contract.dtos).length} 个 DTO，版本 ${contract.version}`)
}

main()
