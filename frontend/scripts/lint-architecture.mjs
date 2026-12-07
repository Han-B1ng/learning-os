import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import ts from 'typescript'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const frontendRoot = path.resolve(__dirname, '..')
const srcRoot = path.join(frontendRoot, 'src')

const ALLOWED_STORE_API_MODULES = new Set([
  'src/api/client',
  'src/api/ownerAuth',
  'src/api/types',
])

const FORBIDDEN_PACKAGES = [
  /^dexie$/,
  /^idb$/,
  /^@tiptap\//,
  /^prosemirror-/,
  /^quill$/,
  /^slate$/,
]

function walkFiles(dir, result = []) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name)
    if (entry.isDirectory()) {
      walkFiles(full, result)
    } else if (entry.isFile()) {
      const name = entry.name
      if ((name.endsWith('.ts') || name.endsWith('.vue')) && !name.endsWith('.spec.ts') && !name.endsWith('.test.ts')) {
        result.push(full)
      }
    }
  }
  return result
}

function extractScripts(filePath, content) {
  if (filePath.endsWith('.ts')) {
    return [{ code: content, scriptKind: ts.ScriptKind.TS }]
  }
  const blocks = []
  const regex = /<script\b[^>]*>([\s\S]*?)<\/script>/gi
  let match
  while ((match = regex.exec(content)) !== null) {
    blocks.push({ code: match[1], scriptKind: ts.ScriptKind.TS })
  }
  return blocks
}

function toPosixRel(absPath) {
  return path.relative(frontendRoot, absPath).split(path.sep).join('/')
}

function resolveImportTarget(fromFileAbs, specifier) {
  let target
  if (specifier.startsWith('@/')) {
    target = path.join(srcRoot, specifier.slice(2))
  } else if (specifier.startsWith('.')) {
    target = path.resolve(path.dirname(fromFileAbs), specifier)
  } else {
    return null
  }
  const rel = toPosixRel(target)
  return rel.replace(/\.(ts|js|mjs|vue)$/, '')
}

function isApiFetchArg(node) {
  if (!node) return false
  if (ts.isStringLiteral(node) || ts.isNoSubstitutionTemplateLiteral(node)) {
    return node.text.startsWith('/api/')
  }
  if (ts.isTemplateExpression(node)) {
    return node.head.text.startsWith('/api/')
  }
  return false
}

const violations = []

// 1. Check package.json for forbidden heavy dependencies
const pkgJson = JSON.parse(fs.readFileSync(path.join(frontendRoot, 'package.json'), 'utf8'))
const allDeps = {
  ...(pkgJson.dependencies ?? {}),
  ...(pkgJson.devDependencies ?? {}),
}
for (const depName of Object.keys(allDeps)) {
  if (FORBIDDEN_PACKAGES.some((pattern) => pattern.test(depName))) {
    violations.push(`package.json: forbidden dependency "${depName}" is not allowed`)
  }
}

// 2. Scan TypeScript AST across frontend/src (non-test .ts and .vue)
const files = walkFiles(srcRoot)
for (const fileAbs of files) {
  const rel = toPosixRel(fileAbs)
  const content = fs.readFileSync(fileAbs, 'utf8')
  const scripts = extractScripts(fileAbs, content)

  for (const { code, scriptKind } of scripts) {
    const sourceFile = ts.createSourceFile(fileAbs, code, ts.ScriptTarget.Latest, true, scriptKind)

    const checkSpecifier = (specifier, node) => {
      const line = sourceFile.getLineAndCharacterOfPosition(node.getStart(sourceFile)).line + 1

      // Rule A: @antv/g6 only inside src/modules/graph/
      if ((specifier === '@antv/g6' || specifier.startsWith('@antv/g6/')) && !rel.startsWith('src/modules/graph/')) {
        violations.push(`${rel}:${line}: @antv/g6 may only be imported inside src/modules/graph/`)
      }

      // Rule B: axios only inside src/api/client.ts
      if ((specifier === 'axios' || specifier.startsWith('axios/')) && rel !== 'src/api/client.ts') {
        violations.push(`${rel}:${line}: axios may only be imported inside src/api/client.ts`)
      }

      const resolved = resolveImportTarget(fileAbs, specifier)
      if (!resolved) return

      // Rule C: src/stores/*.ts may only import client/ownerAuth/types from src/api/
      if (rel.startsWith('src/stores/') && resolved.startsWith('src/api/')) {
        if (!ALLOWED_STORE_API_MODULES.has(resolved)) {
          violations.push(`${rel}:${line}: store may not import business API module "${specifier}"`)
        }
      }

      // Rule D: src/components/* may not import src/modules/* or src/views/*
      if (rel.startsWith('src/components/')) {
        if (resolved.startsWith('src/modules/') || resolved.startsWith('src/views/')) {
          violations.push(`${rel}:${line}: shared component may not import "${specifier}" (${resolved})`)
        }
      }
    }

    const visit = (node) => {
      if (ts.isImportDeclaration(node) && ts.isStringLiteral(node.moduleSpecifier)) {
        checkSpecifier(node.moduleSpecifier.text, node)
      } else if (
        ts.isExportDeclaration(node) &&
        node.moduleSpecifier &&
        ts.isStringLiteral(node.moduleSpecifier)
      ) {
        checkSpecifier(node.moduleSpecifier.text, node)
      } else if (
        ts.isCallExpression(node) &&
        node.expression.kind === ts.SyntaxKind.ImportKeyword &&
        node.arguments.length > 0 &&
        ts.isStringLiteral(node.arguments[0])
      ) {
        checkSpecifier(node.arguments[0].text, node)
      }

      // Rule E: Disallow direct fetch('/api/...') in views, modules, components
      if (
        ts.isCallExpression(node) &&
        (rel.startsWith('src/views/') || rel.startsWith('src/modules/') || rel.startsWith('src/components/'))
      ) {
        const isFetchCall =
          (ts.isIdentifier(node.expression) && node.expression.text === 'fetch') ||
          (ts.isPropertyAccessExpression(node.expression) &&
            ts.isIdentifier(node.expression.expression) &&
            (node.expression.expression.text === 'window' || node.expression.expression.text === 'globalThis') &&
            node.expression.name.text === 'fetch')
        if (isFetchCall && isApiFetchArg(node.arguments[0])) {
          const line = sourceFile.getLineAndCharacterOfPosition(node.getStart(sourceFile)).line + 1
          violations.push(`${rel}:${line}: direct fetch('/api/...') is forbidden; use src/api/ modules`)
        }
      }

      // Rule F: Disallow indexedDB anywhere in src/
      if (ts.isIdentifier(node) && node.text === 'indexedDB') {
        const line = sourceFile.getLineAndCharacterOfPosition(node.getStart(sourceFile)).line + 1
        violations.push(`${rel}:${line}: indexedDB usage is forbidden`)
      }

      ts.forEachChild(node, visit)
    }

    visit(sourceFile)
  }
}

if (violations.length > 0) {
  console.error(`Frontend architecture lint failed with ${violations.length} violation(s):`)
  for (const v of violations) {
    console.error(`  - ${v}`)
  }
  process.exit(1)
}

console.log(`Frontend architecture lint passed (${files.length} source files checked).`)
