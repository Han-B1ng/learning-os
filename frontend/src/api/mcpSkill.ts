import { apiClient } from './client'
import type { LearningOsSkillMarkdown } from './types'

const SKILL_PATH = '/api/v1/mcp/skill.md'

export const MCP_SKILL_CLIENTS = [
  { value: 'claude', label: 'Claude Code', skillsDir: '.claude/skills' },
  { value: 'codex', label: 'Codex', skillsDir: '.agents/skills' },
  { value: 'cursor', label: 'Cursor', skillsDir: '.cursor/skills' },
] as const

export function skillInstallCommand(origin: string, client: (typeof MCP_SKILL_CLIENTS)[number]) {
  const directory = `"$HOME/${client.skillsDir}/learning-os"`
  const url = new URL(SKILL_PATH, origin).href
  return `mkdir -p ${directory} && curl -fsSL '${url}' -o ${directory}/SKILL.md`
}

export async function fetchLearningOsSkill(): Promise<LearningOsSkillMarkdown> {
  const { data } = await apiClient.get<LearningOsSkillMarkdown>(SKILL_PATH, {
    headers: { Accept: 'text/markdown' },
    responseType: 'text',
  })
  return data
}
