package com.learningos.task.api;

import com.learningos.task.vo.InboxTaskResponse;

import java.util.List;
import java.util.UUID;

/**
 * Public read-only interface of the task module for loading default workspace Inbox items.
 */
public interface TaskInboxQueryApi {

    List<InboxTaskResponse> listDefaultInbox(UUID workspaceId);
}
