// DTOs and response projections for backend/openapi.json (V005).

export type UUID = string

export type ISODateTime = string

export type ISODate = string

export type TaskPriority = 'urgent' | 'high' | 'medium' | 'low' | 'none'

export type GraphColorKey = 'blue' | 'yellow' | 'green' | 'purple' | 'gray'

export type WorkflowStatusCategory = 'backlog' | 'todo' | 'in_progress' | 'review' | 'done' | 'canceled'

export interface ActivityLogResponse {
  action: string
  actorType: string
  actorUserId: UUID
  aiConnectionId: UUID | null
  createdAt: ISODateTime
  entityId: UUID
  entityType: string
  id: UUID
  source: string
  summary: Record<string, unknown>
  workspaceId: UUID
}

export interface ActivityPageResponse {
  hasMore: boolean
  items: ActivityLogResponse[]
  nextCursor: string | null
}

export interface AddTaskDependencyRequest {
  blockerTaskId: UUID
}

export interface AiConnectionResponse {
  createdAt: ISODateTime
  expiresAt: ISODateTime | null
  id: UUID
  lastUsedAt: ISODateTime | null
  name: string
  permissions: string[]
  provider: string
  revokedAt: ISODateTime | null
  tokenPrefix: string
  updatedAt: ISODateTime
  workspaceIds: UUID[]
}

export interface BacklinkNodeItem {
  icon: string | null
  id: UUID
  linkId: UUID | null
  name: string
  sourceType: 'knowledge_link' | 'mention'
}

export interface BacklinkTaskItem {
  id: UUID
  identifier: string
  nodeId: UUID | null
  priority: TaskPriority
  sourceType: 'task_knowledge_link' | 'mention'
  statusId: UUID
  title: string
}

export interface CreateAiConnectionRequest {
  expiresAt?: ISODateTime | null
  name: string
  permissions: string[]
  provider: string
  workspaceIds: UUID[]
}

export interface CreateAiConnectionResponse {
  connection: AiConnectionResponse
  plainTextToken: string
}

export interface CreateCommentRequest {
  body: string
}

export interface CreateExternalResourceRequest {
  nodeId?: UUID | null
  resourceType?: 'link' | 'note'
  sort?: number
  taskId?: UUID | null
  title: string
  url: string
}

export interface CreateInboxTaskRequest {
  description?: string | null
  priority?: TaskPriority
  snoozedUntil?: ISODateTime | null
  title: string
}

export interface CreateKnowledgeLinkRequest {
  sourceNodeId: UUID
  targetNodeId: UUID
}

export interface CreateKnowledgeNodeRequest {
  description?: string | null
  icon?: string | null
  name: string
  parentId?: UUID | null
  sort?: number
}

export interface CreateSavedViewRequest {
  displayConfig?: Record<string, unknown>
  filterConfig?: Record<string, unknown>
  icon?: string | null
  name: string
  sort?: number
}

export interface CreateTaskFromTemplateRequest {
  nodeId?: UUID | null
  statusId?: UUID
  templateId: UUID
  title?: string
}

export interface CreateTaskRequest {
  assigneeUserId?: UUID | null
  description?: string | null
  dueDate?: ISODate | null
  nodeId?: UUID | null
  parentTaskId?: UUID | null
  priority?: TaskPriority
  snoozedUntil?: ISODateTime | null
  sort?: number
  startDate?: ISODate | null
  statusId?: UUID
  title: string
}

export interface CreateTaskTemplateRequest {
  defaultPriority?: TaskPriority
  descriptionTemplate?: string | null
  name: string
  nodeId?: UUID | null
  sort?: number
  subtaskTitles?: string[]
}

export interface CreateWorkspaceRequest {
  teamId?: UUID | null
  groupId?: UUID | null
  icon?: string | null
  issuePrefix?: string
  name: string
}

export interface CurrentUser {
  displayName: string
  email: string
  id: UUID
  systemRole: 'admin' | 'user'
}

export interface ExternalResourceResponse {
  createdAt: ISODateTime
  id: UUID
  nodeId: UUID | null
  resourceType: string
  sort: number
  taskId: UUID | null
  title: string
  updatedAt: ISODateTime
  url: string
  workspaceId: UUID
}

export interface GraphLinkResponse {
  createdAt: ISODateTime
  id: UUID
  sourceNodeId: UUID
  targetNodeId: UUID
}

export interface GraphNodeResponse {
  archivedAt: ISODateTime | null
  backlogCount: number
  completionRate: number | null
  defaultColorKey: GraphColorKey
  doneCount: number
  effectiveTaskCount: number
  icon: string | null
  id: UUID
  inProgressCount: number
  isFavorite: boolean
  name: string
  parentId: UUID | null
  pinnedX: number | null
  pinnedY: number | null
  reviewCount: number
  sort: number
  todoCount: number
}

export interface InboxTaskResponse extends Omit<TaskResponse, 'archivedAt' | 'deletedAt' | 'assigneeUserId' | 'assigneeDisplayName'> {
  nodeId: null
  nodeName: null
  parentTaskId: null
}

export interface KnowledgeLinkResponse {
  createdAt: ISODateTime
  id: UUID
  sourceNodeId: UUID
  targetNodeId: UUID
  workspaceId: UUID
}

export interface KnowledgeNodeResponse {
  archivedAt: ISODateTime | null
  createdAt: ISODateTime
  description: string | null
  icon: string | null
  id: UUID
  isFavorite: boolean
  name: string
  parentId: UUID | null
  pinnedX: number | null
  pinnedY: number | null
  sort: number
  updatedAt: ISODateTime
  version: number
  workspaceId: UUID
}

export interface KnowledgeTreeNodeResponse extends KnowledgeNodeResponse {
  children: KnowledgeTreeNodeResponse[]
}

export interface LinkTaskNodeRequest {
  nodeId: UUID
}

export interface LocalGraphEdgeResponse {
  childNodeId: UUID
  parentNodeId: UUID
}

export interface LocalGraphResponse {
  centerNodeId: UUID
  depth: number
  hierarchyEdges: LocalGraphEdgeResponse[]
  links: GraphLinkResponse[]
  nodes: GraphNodeResponse[]
  workspaceId: UUID
}

export interface MoveKnowledgeNodeRequest {
  parentId?: UUID | null
  sort?: number
  version: number
}

export interface NodeBacklinksResponse {
  linkedNodes: BacklinkNodeItem[]
  linkedTasks: BacklinkTaskItem[]
  mentionedByNodes: BacklinkNodeItem[]
  mentionedByTasks: BacklinkTaskItem[]
  nodeId: UUID
  nodeName: string
}

export interface NodeVersionRequest {
  version: number
}

export interface OrganizeTaskRequest {
  nodeId?: UUID | null
  parentTaskId?: UUID | null
  statusId?: UUID
  version: number
}

export interface RestoreKnowledgeNodeRequest {
  moveToRoot?: boolean
  parentId?: UUID | null
  version: number
}

export interface RestoreTaskRequest {
  targetNodeId?: UUID
  version: number
}

export interface SavedViewResponse {
  createdAt: ISODateTime
  displayConfig: Record<string, unknown>
  filterConfig: Record<string, unknown>
  icon: string | null
  id: UUID
  name: string
  sort: number
  updatedAt: ISODateTime
  workspaceId: UUID
}

export interface SessionState {
  authRequired: boolean
  authenticated: boolean
  currentSessionId?: UUID | null
  registrationMode?: string
  user: CurrentUser | null
}

export interface TaskBriefResponse {
  id: UUID
  identifier: string
  statusCategory: WorkflowStatusCategory
  statusId: UUID
  title: string
}

export interface TaskDetailResponse extends TaskResponse {
  blockedBy: TaskBriefResponse[]
  blocking: TaskBriefResponse[]
  linkedNodes: TaskLinkedNodeResponse[]
  subtasks: TaskResponse[]
}

export interface TaskLinkedNodeResponse {
  createdAt: ISODateTime
  nodeId: UUID
  nodeName: string
}

export interface TaskResponse {
  assigneeUserId?: UUID | null
  assigneeDisplayName?: string | null
  archivedAt: ISODateTime | null
  createdAt: ISODateTime
  deletedAt: ISODateTime | null
  description: string | null
  dueDate: ISODate | null
  id: UUID
  identifier: string
  isBlocked: boolean
  nodeId: UUID | null
  nodeName: string | null
  parentTaskId: UUID | null
  priority: TaskPriority
  snoozedUntil: ISODateTime | null
  sort: number
  startDate: ISODate | null
  statusId: UUID
  taskNumber: number
  title: string
  updatedAt: ISODateTime
  version: number
  workspaceId: UUID
}

export interface TaskTemplateView {
  createdAt: ISODateTime
  defaultPriority: TaskPriority
  descriptionTemplate: string | null
  id: UUID
  name: string
  nodeId: UUID | null
  sort: number
  subtaskTitles: string[]
  updatedAt: ISODateTime
  workspaceId: UUID
}

export interface TaskVersionRequest {
  version: number
}

export interface TrashedNodeItem {
  deletedAt: ISODateTime
  id: UUID
  name: string
  parentActive: boolean
  parentId: UUID | null
  version: number
}

export interface TrashedTaskItem {
  deletedAt: ISODateTime
  id: UUID
  primaryNodeActive: boolean
  primaryNodeId: UUID | null
  primaryNodeName: string | null
  taskKey: string
  title: string
  version: number
}

export interface LoginRequest {
  deviceLabel?: string | null
  email: string
  password: string
}

export interface RegisterRequest {
  deviceLabel?: string | null
  displayName: string
  email: string
  inviteCode: string
  password: string
}

export interface RefreshRequest {
  refreshToken?: string | null
}

export interface AuthTokenResponse {
  accessToken: string
  expiresAt: ISODateTime
  refreshToken: string
  session: SessionState
}

export interface UpdateProfileRequest {
  displayName: string
}

export interface ChangePasswordRequest {
  currentPassword: string
  newPassword: string
}

export interface ChangePasswordResponse {
  accessToken: string
  expiresAt: ISODateTime
  session: SessionState
}

export interface ActiveSessionView {
  createdAt: ISODateTime
  current: boolean
  deviceLabel: string | null
  expiresAt: ISODateTime
  id: UUID
  ipSummary: string | null
  lastActiveAt: ISODateTime
}

export interface RevokeOthersResponse {
  revokedCount: number
}

export interface InviteView {
  code: string
  createdAt: ISODateTime
  createdByEmail: string
  createdByName: string
  expiresAt: ISODateTime | null
  id: UUID
  maxUses: number
  note: string | null
  remainingUses: number
  revokedAt: ISODateTime | null
  status: 'active' | 'revoked' | 'expired' | 'exhausted'
  usedCount: number
}

export interface CreateInviteRequest {
  expiresInHours?: number | null
  maxUses?: number | null
  note?: string | null
}

export interface AdminUserView {
  createdAt: ISODateTime
  displayName: string
  email: string
  id: UUID
  lastLoginAt: ISODateTime | null
  status: 'active' | 'disabled'
  systemRole: 'admin' | 'user'
}

export interface UpdateUserStatusRequest {
  status: 'active' | 'disabled'
}

export interface UpdateKnowledgeNodeRequest {
  clearPin?: boolean
  description?: string | null
  icon?: string | null
  isFavorite?: boolean
  name?: string
  pinnedX?: number | null
  pinnedY?: number | null
  sort?: number
  version: number
}

export interface UpdateSavedViewRequest {
  displayConfig?: Record<string, unknown>
  filterConfig?: Record<string, unknown>
  icon?: string | null
  name?: string
  sort?: number
}

export interface UpdateTaskRequest {
  assigneeUserId?: UUID | null
  clearAssignee?: boolean
  clearSnooze?: boolean
  description?: string | null
  dueDate?: ISODate | null
  priority?: TaskPriority
  snoozedUntil?: ISODateTime | null
  sort?: number
  startDate?: ISODate | null
  statusId?: UUID
  title?: string
  version: number
}

export interface UpdateWorkspaceRequest {
  teamId?: UUID | null
  groupId?: UUID | null
  clearGroup?: boolean
  icon?: string | null
  name?: string
  version: number
}

export interface WorkflowStatusResponse {
  category: WorkflowStatusCategory
  color: string | null
  id: UUID
  isDefault: boolean
  name: string
  scopeNodeId: UUID | null
  sort: number
}

export interface WorkspaceGraphResponse {
  links: GraphLinkResponse[]
  nodes: GraphNodeResponse[]
  workspaceId: UUID
}

export interface WorkspaceResponse {
  teamId?: UUID | null
  teamName?: string | null
  groupId?: UUID | null
  groupName?: string | null
  myRole?: WorkspaceRole
  createdAt: ISODateTime
  icon: string | null
  id: UUID
  issuePrefix: string
  name: string
  updatedAt: ISODateTime
  version: number
}

export interface WorkspaceTrashResponse {
  trashedNodes: TrashedNodeItem[]
  trashedTasks: TrashedTaskItem[]
  workspaceId: UUID
}

export interface ListTasksParams {
  assigneeUserId?: UUID
  nodeId?: UUID
  includeSubtree?: boolean
  statusId?: UUID
  priority?: TaskPriority
  includeInbox?: boolean
  includeSnoozed?: boolean
}

export interface ListInboxParams {
  includeSnoozed?: boolean
  priority?: TaskPriority
}

export interface ListActivitiesParams {
  entityType?: 'task' | 'knowledge_node'
  entityId?: UUID
  limit?: number
  cursor?: string
}

export interface ListResourcesParams {
  nodeId?: UUID
  taskId?: UUID
}

// ---- V2 Wave 2: Planning (Cycles, Milestones) & Reviews ----

export type CycleStatus = 'upcoming' | 'active' | 'completed'

export type ReviewOutcome = 'solid' | 'fuzzy' | 'revisit'

export interface AttachTasksRequest {
  taskIds: UUID[]
}

export interface CreateCycleRequest {
  endDate: ISODate
  goal?: string | null
  name: string
  startDate: ISODate
  status?: CycleStatus
}

export interface UpdateCycleRequest {
  endDate?: ISODate
  goal?: string | null
  name?: string
  startDate?: ISODate
  status?: CycleStatus
  version?: number
}

export interface RolloverCycleRequest {
  markSourceCompleted?: boolean
  targetCycleId: UUID
}

export interface CycleRolloverResponse {
  rolledOverCount: number
  sourceCycleId: UUID
  sourceStatus: CycleStatus
  targetCycleId: UUID
}

export interface PlanningTaskSummaryResponse {
  completedAt: ISODateTime | null
  dueDate: ISODate | null
  id: UUID
  issueKey: string
  nodeId: UUID | null
  nodeName: string | null
  priority: TaskPriority
  startDate: ISODate | null
  statusCategory: WorkflowStatusCategory
  statusName: string
  title: string
}

export interface LearningCycleResponse {
  createdAt: ISODateTime
  doneTaskCount: number
  endDate: ISODate
  goal: string | null
  id: UUID
  name: string
  startDate: ISODate
  status: CycleStatus
  tasks: PlanningTaskSummaryResponse[]
  totalTaskCount: number
  updatedAt: ISODateTime
  version: number
  workspaceId: UUID
}

export interface CreateMilestoneRequest {
  description?: string | null
  name: string
  sort?: number
  targetDate?: ISODate | null
}

export interface UpdateMilestoneRequest {
  clearTargetDate?: boolean
  completed?: boolean
  description?: string | null
  name?: string
  sort?: number
  targetDate?: ISODate | null
  version?: number
}

export interface LearningMilestoneResponse {
  completed: boolean
  completedAt: ISODateTime | null
  createdAt: ISODateTime
  description: string | null
  doneTaskCount: number
  id: UUID
  name: string
  sort: number
  targetDate: ISODate | null
  tasks: PlanningTaskSummaryResponse[]
  totalTaskCount: number
  updatedAt: ISODateTime
  version: number
  workspaceId: UUID
}

export interface CreateReviewRecordRequest {
  nextReviewDate?: ISODate | null
  nodeId?: UUID | null
  note?: string | null
  outcome?: ReviewOutcome
  taskId?: UUID | null
}

export interface ReviewRecordResponse {
  reviewerUserId?: UUID | null
  reviewerDisplayName?: string | null
  createdAt: ISODateTime
  id: UUID
  nextReviewDate: ISODate | null
  nodeId: UUID | null
  nodeName: string | null
  note: string | null
  outcome: ReviewOutcome
  reviewedAt: ISODateTime
  taskId: UUID | null
  taskIssueKey: string | null
  taskTitle: string | null
  updatedAt: ISODateTime
  workspaceId: UUID
}

export interface ListReviewsParams {
  nodeId?: UUID
  taskId?: UUID
  dueBefore?: ISODate
  limit?: number
}

// ---- V2 Wave 3: Scoped Workflows & Notion On-Demand Adapter ----

export interface WorkflowStatusSeedItem {
  category: WorkflowStatusCategory
  color: string
  isDefault?: boolean
  name: string
  sort?: number
}

export interface CreateNodeWorkflowOverrideRequest {
  statuses?: WorkflowStatusSeedItem[]
}

export interface UpdateWorkflowStatusRequest {
  color?: string
  name?: string
  sort?: number
}

export interface EffectiveWorkflowResponse {
  effectiveScopeNodeId: UUID | null
  effectiveScopeNodeName: string | null
  hasDirectOverride: boolean
  nodeId: UUID
  statuses: WorkflowStatusResponse[]
}

export interface WorkflowMigrationPreviewRequest {
  targetNodeId?: UUID | null
}

export interface WorkflowMigrationMappingItem {
  category: WorkflowStatusCategory
  fromStatusId: UUID
  fromStatusName: string
  taskCount: number
  toStatusId: UUID
  toStatusName: string
}

export interface WorkflowMigrationPreviewResponse {
  affectedTaskCount: number
  mappings: WorkflowMigrationMappingItem[]
  sourceScopeNodeId: UUID | null
  targetScopeNodeId: UUID | null
  targetScopeNodeName: string | null
}

export interface UpsertNotionIntegrationRequest {
  defaultParentPageId?: string | null
  externalWorkspaceName?: string | null
  token: string
  verifyConnection?: boolean
}

export interface NotionIntegrationStatusResponse {
  authMode: string | null
  connected: boolean
  defaultParentPageId: string | null
  encryptionAvailable: boolean
  externalWorkspaceName: string | null
  maskedHint: string | null
  updatedAt: ISODateTime | null
}

export interface NotionSearchRequest {
  pageSize?: number
  query?: string | null
}

export interface NotionPageSummaryResponse {
  lastEditedTime: string | null
  pageId: string
  title: string
  url: string
}

export interface NotionPagePreviewResponse {
  markdownSummary: string
  pageId: string
  resourceId: UUID
  syncedAt: ISODateTime
  title: string
  truncated: boolean
  url: string
}

export interface ArchiveTaskToNotionRequest {
  parentPageId?: string | null
}

export interface NotionArchiveResultResponse {
  createdResourceId: UUID
  pageId: string
  pageUrl: string
  taskId: UUID
  title: string
}

export interface SessionSnapshot {
  authenticated: boolean
  authRequired: boolean
  currentSessionId?: UUID | null
  registrationMode?: string | null
  user?: CurrentUser | null
}

export interface WorkspaceBootstrapData {
  cycles?: LearningCycleResponse[]
  inbox: InboxTaskResponse[]
  statuses: WorkflowStatusResponse[]
  tasks?: TaskResponse[]
  tree: KnowledgeTreeNodeResponse[]
  views: SavedViewResponse[]
}

export interface BootstrapResponse {
  activeWorkspaceId: UUID | null
  bootstrapData: WorkspaceBootstrapData | null
  session: SessionSnapshot
  workspaces: WorkspaceResponse[]
}

// GET /api/v1/mcp/skill.md, text/markdown.
export type LearningOsSkillMarkdown = string

export interface KnowledgeSearchHit {
  type: 'node' | 'task' | 'review' | 'resource'
  id: UUID
  nodeId?: UUID | null
  taskId?: UUID | null
  label: string
  identifier?: string | null
  nodePath: string
  snippet: string
  url?: string | null
}

export type WorkspaceRole = 'owner' | 'admin' | 'member' | 'viewer'

export interface TeamResponse {
  id: UUID
  name: string
  slug: string
  description: string | null
  icon: string | null
  myRole: WorkspaceRole
  memberCount: number
  workspaceCount: number
}

export interface CreateTeamRequest {
  name: string
  slug?: string
  description?: string
  icon?: string
}

export interface UpdateTeamRequest {
  name?: string
  description?: string
  icon?: string
}

export interface AddTeamMemberRequest {
  email: string
  role: Exclude<WorkspaceRole, 'owner'>
}

export interface UpdateTeamMemberRequest {
  role: WorkspaceRole
}

export interface WorkspaceMemberResponse {
  userId: UUID
  email: string
  displayName: string
  role: WorkspaceRole
  createdAt: string
}

export interface WorkspaceGroupResponse {
  id: UUID
  ownerUserId: UUID | null
  teamId: UUID | null
  name: string
  sort: number
}

export interface CreateWorkspaceGroupRequest {
  teamId?: UUID
  name: string
  sort?: number
}

export interface UpdateWorkspaceGroupRequest {
  name?: string
  sort?: number
}

export interface MasteryBreakdown {
  solidCount: number
  fuzzyCount: number
  revisitCount: number
  totalCount: number
}

export interface DueReviewItem {
  latestReviewId: UUID
  targetType: 'task' | 'node' | string
  taskId: UUID | null
  taskTitle: string | null
  taskIssueKey: string | null
  nodeId: UUID | null
  nodeName: string | null
  lastOutcome: ReviewOutcome
  lastNote: string | null
  nextReviewDate: ISODate
  overdue: boolean
  solidStreak: number
  recommendedNextDays: number
  reviewedAt: ISODateTime | null
}

export interface RecentCompletedCycle {
  id: UUID
  name: string
  startDate: ISODate
  endDate: ISODate
}

export interface CycleDigest {
  totalCycles: number
  completedCycles: number
  activeCycles: number
  totalMilestones: number
  completedMilestones: number
  recentCompletedCycles: RecentCompletedCycle[]
}

export interface PlanningReviewSummaryResponse {
  dueTodayCount: number
  overdueCount: number
  reviewedLast7Days: number
  reviewedLast30Days: number
  masteryBreakdown: MasteryBreakdown
  dueQueue: DueReviewItem[]
  cycleDigest: CycleDigest
}

export interface WorkspaceImportItem {
  folderPath: string
  kind: 'node' | 'node_description' | 'task' | 'inbox_task'
  name: string
  path: string
  reused: boolean
}

export interface WorkspaceImportResponse {
  items: WorkspaceImportItem[]
  linksCreated: number
  linksToCreate: number
  nodesCreated: number
  nodesReused: number
  nodesToCreate: number
  preview: boolean
  skippedFiles: string[]
  tasksCreated: number
  tasksToCreate: number
}
