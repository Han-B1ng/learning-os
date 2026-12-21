---
name: learning-os
description: Use when the user studies technical concepts, debugs tricky engineering problems, plans learning cycles, reviews knowledge, or asks to search, record, organize, or connect notes and tasks in Learning OS via MCP.
---

# Learning OS

Use the connected Learning OS MCP server to build a durable learning record while working on the user's actual problem.

| Component | Responsibility |
| --- | --- |
| Learning OS | Store, organize, and visualize knowledge and tasks |
| MCP | Provide standardized read and write interfaces |
| Skill | Define workflows and recording conventions |
| Agent | Think, judge, remember, and execute |

## Decide what to keep

Record the result when it has value in a future session:

- You solved a difficult technical problem and can explain the general mechanism.
- You verified how an implementation or its source code actually works.
- You isolated a root cause and found a check that distinguishes it from similar failures.
- You compared designs and reached a conclusion tied to explicit constraints.
- You identified a concrete experiment or learning task with a verifiable outcome.

Keep the principle, assumptions, boundary cases, counterexamples, and reasoning that connect the evidence to the conclusion.
Include the smallest command or code sample that can reproduce or verify the result, and link to primary sources.
Condense transient errors, verbose logs, and command history into a symptom, diagnosis, and verification.
Skip greetings, routine chatter, and timelines without a conclusion.
Mark unverified explanations as hypotheses and give each useful hypothesis a test.

## Find the home before writing

1. Resolve the target using `list_workspaces` when the workspace is unknown. Reuse the authorized workspace ID during the session.
2. Call `get_knowledge_tree` with `compact: true` to see the existing subject areas. Use the returned parent IDs to follow the hierarchy.
3. Call `search_knowledge` with a literal term. Start with the distinctive name, acronym, or symbol. Short terms such as `锁`, `GC`, and `B+` work.
4. Use `types`, `nodeId`, or `includeSubtree` to narrow noisy results. Read the result snippets and paths first.
5. Use `batch_get_knowledge` when you need the full note, a candidate record's context, or several related records together. Pass `include: []` for core records, or request the context sections you need.
6. When the same topic and purpose already exist, use `append_content` to add the new finding. Create a record when it has a distinct purpose or should be tracked independently.

Search with a synonym or related mechanism if the first term yields only near matches.
A resource or review hit can point to the owning task or node through its target IDs.

## Choose the record

| Situation | Where to put it |
| --- | --- |
| A useful idea or action with unclear ownership | Inbox via `quick_record` or `capture_inbox` |
| An Inbox task whose primary subject is now clear | File into a knowledge node via `organize_task` (no `version` required) |
| A durable topic or experiment with a clear subject | Task under the existing knowledge node via `quick_record` |
| A reusable category without a suitable parent | A knowledge node under the nearest relevant subject |
| A scheduled learning push | Attach the task to its cycle and milestone via `manage_planning_item` |
| A self-check of recall or understanding | Independent review via `record_learning_review` |
| A short progress note on existing work | `add_progress_comment` or capture-only `append_content` |

Use a title that names the mechanism, outcome, or question.

- “Why Raft commits only entries from its current term by counting replicas”
- “Verify B+ tree page split behavior with ascending keys”
- “Reproduce the lock-order inversion in the worker shutdown path”

A node is a category that can hold multiple related tasks over time. Reuse existing nodes and keep the tree shallow.
Give a task one primary home and use cross-links for secondary subjects.
Keep follow-up work in its own task when it can be scheduled or verified independently.

## Write the smallest complete record

Match the language of the user and the existing workspace (for example, use Chinese headings such as `## 结论`、`## 核心机制`、`## 边界与反例`、`## 验证`、`## 参考` in a Chinese workspace). Use only the sections that fit the material:

```markdown
## Conclusion
State the result and where it holds.

## Mechanism
Explain the decisive step, invariant, or cause.

## Boundary and counterexample
Describe the condition where the conclusion changes.

## Verify
Give the minimal experiment and expected observation.

## References
Link primary sources or the implementation location.
```

For debugging, include the observable symptom, the root cause, the fix, and the verification.
For comparisons, state the alternatives, decisive constraint, and trade-off accepted.
For an experiment, write the question, method, and success criterion while the result is pending.
Attach URLs with `quick_record.resources` when creating a task or `add_external_resource` for an existing record.

### Add a finding to existing work

Call `append_content` with `workspaceId`, `targetType`, `targetId`, and `markdown`.
Use `heading` for a distinct section such as “Boundary cases”.
For a task, include `statusId` when the new evidence also warrants a status change. Resolve the status from the effective node workflow when its ID is unknown.
Write-enabled connections append to the description. Capture-only connections leave a progress comment.

Use `update_task` or `update_knowledge_node` for a field change or a deliberate rewrite. Omit `version` for ordinary edits.
Pass the version from a prior read when an edit depends on the exact snapshot you saw.
After a version conflict, read the target and reconcile the overlapping changes.

### Create a task in one call

Send `workspaceId`, `title`, and optional `markdown`, `priority`, and `resources` to `quick_record`.
Supply `nodeId` when the primary home is clear. A write-enabled connection files the task there.
Without a node or write permission, use the returned Inbox record as the place to continue.

## Plan and review independently

Attach existing tasks to the active cycle or relevant milestone when they contribute to a planned outcome.
Use `list_planning_horizon` to find the correct planning IDs and due reviews.
Use `manage_planning_item` with the `attach_tasks` action to associate them without changing their primary node.

After a meaningful recall attempt, use `record_learning_review` with exactly one of `nodeId` and `taskId`.
Use the note to record an explanation in your own words and the specific gap that remains.
Choose an outcome based on demonstrated recall:

- `solid`: recalled the mechanism and handled a boundary case.
- `fuzzy`: remembered the result but needed a hint for the mechanism.
- `revisit`: missed a central idea or could not apply it.

Set `nextReviewDate` based on the gap and the learning plan.
Keep the review independent of task completion. Workflow status tracks execution. Reviews track understanding.

## Maintain the tree and graph

Use the knowledge tree for primary classification.
Use `link_knowledge` to express meaningful relationships between records:

- `nodeLinks` connects concepts, such as WAL and Raft log replication, across branches.
- `taskNodes` attaches a task to a secondary subject when it is useful from both places.
- `taskDependencies` indicates that one task must precede another. Set `blockerTaskId` to the prerequisite.

Group related links into one call. Repeated links are skipped.
Use `get_local_graph` to see nearby concepts. Start at depth 1 and expand if the next hop matters.
Read relevant neighbor nodes and tasks using one `batch_get_knowledge` call.
When revisiting a subject, append corrected reasoning and cite the evidence that changed the conclusion.
Keep the graph navigable by linking relationships you can explain in a sentence.

## Keep each interaction small

- Reuse known workspace, node, and task IDs within the session.
- Search narrow terms first, then expand scope when the result set calls for it.
- Use `search_tasks` with `compact: true` when you need workflow fields and an excerpt.
- Batch selected IDs when moving from snippets to full context.
- Write the new material directly with `append_content` when you already know the target.
- Close with the affected record or task identifier and the outcome you saved.

## Example

While learning Raft, you verify why a new leader cannot commit an older-term entry by counting replicas alone.

1. Search for “Raft” and “current term”. Find the existing log-replication task.
2. Append the counterexample, the current-term commitment rule, and a primary-source link.
3. Link the replication node to the WAL node if that relationship helps explain persistence and recovery.
4. Record a `fuzzy` review with its next review date if you needed help reconstructing the counterexample.
