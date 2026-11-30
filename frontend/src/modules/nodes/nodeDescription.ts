export interface SplitNodeDescription {
  summary: string | null
  rest: string
}

const NON_SUMMARY_BLOCK_RE = /^\s*(?:#|>|[-*+]\s|\d+\.\s|```)/

export function splitNodeDescription(description: string | null | undefined): SplitNodeDescription {
  const normalized = (description ?? '').replace(/\r\n/g, '\n')
  if (!normalized.trim()) {
    return { summary: null, rest: '' }
  }

  const blocks = normalized.split(/\n\s*\n/)
  const summaryBlockIndex = blocks.findIndex(
    (block) => block.trim() && !NON_SUMMARY_BLOCK_RE.test(block),
  )

  if (summaryBlockIndex === -1) {
    return { summary: null, rest: normalized.trim() }
  }

  const lines = blocks[summaryBlockIndex]!.trim().split('\n')
  const summary = lines[0]?.trim() || null
  const blockTail = lines.slice(1).join('\n').trim()

  const remainingBlocks = [
    ...blocks.slice(0, summaryBlockIndex),
    ...(blockTail ? [blockTail] : []),
    ...blocks.slice(summaryBlockIndex + 1),
  ]
    .map((block) => block.trim())
    .filter(Boolean)

  return {
    summary,
    rest: remainingBlocks.join('\n\n'),
  }
}
