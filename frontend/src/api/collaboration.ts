import { apiClient } from './client'
import type {
  AddTeamMemberRequest, CreateTeamRequest, CreateWorkspaceGroupRequest, TeamResponse,
  UpdateTeamMemberRequest, UpdateTeamRequest, UpdateWorkspaceGroupRequest, UUID,
  WorkspaceGroupResponse, WorkspaceMemberResponse,
} from './types'

const teams = '/api/v1/teams'
const groups = '/api/v1/workspace-groups'

export async function listTeams() {
  return (await apiClient.get<TeamResponse[]>(teams)).data
}

export async function createTeam(payload: CreateTeamRequest) {
  return (await apiClient.post<TeamResponse>(teams, payload)).data
}

export async function updateTeam(id: UUID, payload: UpdateTeamRequest) {
  return (await apiClient.patch<TeamResponse>(`${teams}/${id}`, payload)).data
}

export async function listTeamMembers(id: UUID) {
  return (await apiClient.get<WorkspaceMemberResponse[]>(`${teams}/${id}/members`)).data
}

export async function addTeamMember(id: UUID, payload: AddTeamMemberRequest) {
  return (await apiClient.post<WorkspaceMemberResponse>(`${teams}/${id}/members`, payload)).data
}

export async function updateTeamMember(id: UUID, userId: UUID, payload: UpdateTeamMemberRequest) {
  return (await apiClient.patch<WorkspaceMemberResponse>(`${teams}/${id}/members/${userId}`, payload)).data
}

export async function removeTeamMember(id: UUID, userId: UUID) {
  await apiClient.delete(`${teams}/${id}/members/${userId}`)
}

export async function listWorkspaceGroups() {
  return (await apiClient.get<WorkspaceGroupResponse[]>(groups)).data
}

export async function createWorkspaceGroup(payload: CreateWorkspaceGroupRequest) {
  return (await apiClient.post<WorkspaceGroupResponse>(groups, payload)).data
}

export async function updateWorkspaceGroup(id: UUID, payload: UpdateWorkspaceGroupRequest) {
  return (await apiClient.patch<WorkspaceGroupResponse>(`${groups}/${id}`, payload)).data
}

export async function removeWorkspaceGroup(id: UUID) {
  await apiClient.delete(`${groups}/${id}`)
}

export async function listWorkspaceMembers(id: UUID) {
  return (await apiClient.get<WorkspaceMemberResponse[]>(`/api/v1/workspaces/${id}/members`)).data
}
