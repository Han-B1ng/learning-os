package com.learningos.workspace.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.learningos.workspace.entity.WorkspaceEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.UUID;

@Mapper
public interface WorkspaceMapper extends BaseMapper<WorkspaceEntity> {

    class AllocatedTaskNumberRow {
        private String issuePrefix;
        private long taskNumber;

        public String getIssuePrefix() {
            return issuePrefix;
        }

        public void setIssuePrefix(String issuePrefix) {
            this.issuePrefix = issuePrefix;
        }

        public long getTaskNumber() {
            return taskNumber;
        }

        public void setTaskNumber(long taskNumber) {
            this.taskNumber = taskNumber;
        }
    }

    @Select("""
            UPDATE workspaces
            SET next_task_number = next_task_number + 1
            WHERE id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NULL
            RETURNING issue_prefix, next_task_number - 1 AS task_number
            """)
    AllocatedTaskNumberRow allocateNextTaskNumber(@Param("workspaceId") UUID workspaceId);
}
