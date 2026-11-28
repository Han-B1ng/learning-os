/**
 * Strict TypeScript API types aligned with backend/openapi.json (OpenAPI 3.1.0).
 */

export type UUID = string
export type ISODateTime = string

export type GraphColorKey = 'blue' | 'yellow' | 'green' | 'purple' | 'gray'

export type WorkflowStatusCategory =
  | 'backlog'
  | 'todo'
  | 'in_progress'
  | 'review'
  | 'done'
  | 'canceled'

// ---------------------------------------------------------------------------
// Workspaces
// ---------------------------------------------------------------------------

export interface WorkspaceResponse {
  id: UUID
  name: string
  icon?: string | null
  version: number
  createdAt: ISODateTime
  updatedAt: ISODateTime
}

export interface CreateWorkspaceRequest {
  name: string
  icon?: string | null
}

export interface UpdateWorkspaceRequest {
  name?: string
  icon?: string | null
  version: number
}

// ---------------------------------------------------------------------------
// Knowledge Tree
// ---------------------------------------------------------------------------

export interface KnowledgeNodeResponse {
  id: UUID
  workspaceId: UUID
  parentId?: UUID | null
  name: string
  description?: string | null
  icon?: string | null
  sort: number
  version: number
  createdAt: ISODateTime
  updatedAt: ISODateTime
}

export interface KnowledgeTreeNodeResponse extends KnowledgeNodeResponse {
  children: KnowledgeTreeNodeResponse[]
}

export interface CreateKnowledgeNodeRequest {
  name: string
  parentId?: UUID | null
  description?: string | null
  icon?: string | null
  sort?: number
}

export interface UpdateKnowledgeNodeRequest {
  name?: string
  description?: string | null
  icon?: string | null
  sort?: number
  version: number
}

export interface MoveKnowledgeNodeRequest {
  parentId?: UUID | null
  sort?: number
  version: number
}

// ---------------------------------------------------------------------------
// Inbox
// ---------------------------------------------------------------------------

export interface InboxTaskResponse {
  id: UUID
  workspaceId: UUID
  nodeId: null
  parentTaskId: null
  statusId: UUID
  title: string
  description?: string | null
  sort: number
  version: number
  createdAt: ISODateTime
  updatedAt: ISODateTime
}

export interface CreateInboxTaskRequest {
  title: string
  description?: string | null
}

// ---------------------------------------------------------------------------
// Workflow Statuses & Tasks (Stage 2A)
// ---------------------------------------------------------------------------

export interface WorkflowStatusResponse {
  id: UUID
  name: string
  category: WorkflowStatusCategory | string
  color?: string | null
  sort: number
  isDefault: boolean
}

export interface TaskResponse {
  id: UUID
  workspaceId: UUID
  nodeId?: UUID | null
  parentTaskId?: UUID | null
  statusId: UUID
  title: string
  description?: string | null
  sort: number
  version: number
  createdAt: ISODateTime
  updatedAt: ISODateTime
}

export interface TaskDetailResponse extends TaskResponse {
  subtasks: TaskResponse[]
}

export interface CreateTaskRequest {
  title: string
  description?: string | null
  nodeId?: UUID | null
  parentTaskId?: UUID | null
  statusId?: UUID | null
  sort?: number
}

export interface UpdateTaskRequest {
  title?: string
  description?: string | null
  statusId?: UUID | null
  sort?: number
  version: number
}

export interface OrganizeTaskRequest {
  nodeId?: UUID | null
  parentTaskId?: UUID | null
  statusId?: UUID | null
  version: number
}

export interface ListTasksParams {
  nodeId?: UUID
  statusId?: UUID
  includeInbox?: boolean
}

// ---------------------------------------------------------------------------
// Knowledge Graph (Stage 2A)
// ---------------------------------------------------------------------------

export interface GraphNodeResponse {
  id: UUID
  parentId?: UUID | null
  name: string
  icon?: string | null
  sort: number
  effectiveTaskCount: number
  doneCount: number
  inProgressCount: number
  reviewCount: number
  todoCount: number
  backlogCount: number
  completionRate?: number | null
  defaultColorKey: GraphColorKey
}

export interface WorkspaceGraphResponse {
  workspaceId: UUID
  nodes: GraphNodeResponse[]
}
