import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import ts from 'typescript'
import { describe, expect, it } from 'vitest'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const repoRoot = path.resolve(__dirname, '../../..')
const openApiPath = path.join(repoRoot, 'backend/openapi.json')
const typesTsPath = path.join(__dirname, 'types.ts')

interface ParsedInterface {
  ownKeys: Set<string>
  extendsClauses: Array<{ baseName: string; omittedKeys: Set<string> }>
}

function getPropertyName(nameNode: ts.PropertyName): string | null {
  if (ts.isIdentifier(nameNode) || ts.isStringLiteral(nameNode) || ts.isNumericLiteral(nameNode)) {
    return nameNode.text
  }
  return null
}

function extractStringLiteralUnion(typeNode: ts.TypeNode): Set<string> {
  const keys = new Set<string>()
  const collect = (node: ts.TypeNode) => {
    if (ts.isLiteralTypeNode(node) && ts.isStringLiteral(node.literal)) {
      keys.add(node.literal.text)
    } else if (ts.isUnionTypeNode(node)) {
      for (const member of node.types) collect(member)
    }
  }
  collect(typeNode)
  return keys
}

function parseExportedInterfaces(filePath: string): Map<string, Set<string>> {
  const sourceText = fs.readFileSync(filePath, 'utf8')
  const sourceFile = ts.createSourceFile(filePath, sourceText, ts.ScriptTarget.Latest, true)
  const raw = new Map<string, ParsedInterface>()

  for (const stmt of sourceFile.statements) {
    const isExported =
      ts.canHaveModifiers(stmt) &&
      ts.getModifiers(stmt)?.some((m) => m.kind === ts.SyntaxKind.ExportKeyword)
    if (!isExported) continue

    if (ts.isInterfaceDeclaration(stmt)) {
      const ownKeys = new Set<string>()
      for (const member of stmt.members) {
        if (ts.isPropertySignature(member)) {
          const propName = getPropertyName(member.name)
          if (propName) ownKeys.add(propName)
        }
      }
      const extendsClauses: ParsedInterface['extendsClauses'] = []
      for (const clause of stmt.heritageClauses ?? []) {
        if (clause.token !== ts.SyntaxKind.ExtendsKeyword) continue
        for (const expr of clause.types) {
          if (ts.isIdentifier(expr.expression)) {
            const name = expr.expression.text
            if (name === 'Omit' && expr.typeArguments && expr.typeArguments.length === 2) {
              const [targetArg, omitArg] = expr.typeArguments
              if (ts.isTypeReferenceNode(targetArg) && ts.isIdentifier(targetArg.typeName)) {
                extendsClauses.push({
                  baseName: targetArg.typeName.text,
                  omittedKeys: extractStringLiteralUnion(omitArg),
                })
              }
            } else {
              extendsClauses.push({ baseName: name, omittedKeys: new Set() })
            }
          }
        }
      }
      raw.set(stmt.name.text, { ownKeys, extendsClauses })
    } else if (ts.isTypeAliasDeclaration(stmt) && ts.isTypeLiteralNode(stmt.type)) {
      const ownKeys = new Set<string>()
      for (const member of stmt.type.members) {
        if (ts.isPropertySignature(member)) {
          const propName = getPropertyName(member.name)
          if (propName) ownKeys.add(propName)
        }
      }
      raw.set(stmt.name.text, { ownKeys, extendsClauses: [] })
    }
  }

  const resolved = new Map<string, Set<string>>()
  const resolveKeys = (name: string, stack = new Set<string>()): Set<string> => {
    const cached = resolved.get(name)
    if (cached) return cached
    const def = raw.get(name)
    if (!def || stack.has(name)) return new Set()
    stack.add(name)
    const keys = new Set<string>()
    for (const ext of def.extendsClauses) {
      for (const k of resolveKeys(ext.baseName, stack)) {
        if (!ext.omittedKeys.has(k)) keys.add(k)
      }
    }
    for (const k of def.ownKeys) keys.add(k)
    resolved.set(name, keys)
    return keys
  }

  for (const name of raw.keys()) {
    resolveKeys(name)
  }
  return resolved
}

describe('OpenAPI contract sync with src/api/types.ts', () => {
  it('documents the public Skill as a Markdown string', () => {
    const spec = JSON.parse(fs.readFileSync(openApiPath, 'utf8'))
    const response = spec.paths['/api/v1/mcp/skill.md'].get.responses['200']
    expect(response.content['text/markdown'].schema.type).toBe('string')
  })

  it('exports every OpenAPI component schema (except JsonNode) with identical property keys', () => {
    const openApi = JSON.parse(fs.readFileSync(openApiPath, 'utf8')) as {
      components: { schemas: Record<string, { properties?: Record<string, unknown> }> }
    }
    const tsSchemas = parseExportedInterfaces(typesTsPath)
    const missingSchemas: string[] = []
    const mismatchedSchemas: string[] = []

    for (const [schemaName, schemaDef] of Object.entries(openApi.components.schemas)) {
      if (schemaName === 'JsonNode') continue

      const tsKeys = tsSchemas.get(schemaName)
      if (!tsKeys) {
        missingSchemas.push(schemaName)
        continue
      }

      const openApiKeys = Object.keys(schemaDef.properties ?? {}).sort()
      const actualKeys = [...tsKeys].sort()
      if (JSON.stringify(openApiKeys) !== JSON.stringify(actualKeys)) {
        mismatchedSchemas.push(
          `${schemaName}: openapi=[${openApiKeys.join(', ')}] vs ts=[${actualKeys.join(', ')}]`,
        )
      }
    }

    expect(missingSchemas, 'Missing exported schemas in src/api/types.ts').toEqual([])
    expect(mismatchedSchemas, 'Property key mismatches between openapi.json and src/api/types.ts').toEqual([])
  })
})
