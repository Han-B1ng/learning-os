package com.learningos.integration.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.learningos.integration.entity.WorkspaceIntegrationEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.Instant;
import java.util.UUID;

@Mapper
public interface WorkspaceIntegrationMapper extends BaseMapper<WorkspaceIntegrationEntity> {

    @Select("""
            SELECT id, workspace_id, provider, auth_mode, encrypted_credentials, masked_hint,
                   external_workspace_name, default_parent_page_id, created_at, updated_at
            FROM workspace_integrations
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND provider = #{provider}
            """)
    WorkspaceIntegrationEntity findByWorkspaceAndProvider(
            @Param("workspaceId") UUID workspaceId,
            @Param("provider") String provider
    );

    @Update("""
            UPDATE workspace_integrations
            SET auth_mode = #{authMode},
                encrypted_credentials = #{encryptedCredentials},
                masked_hint = #{maskedHint},
                external_workspace_name = #{externalWorkspaceName},
                default_parent_page_id = #{defaultParentPageId},
                updated_at = #{updatedAt}
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND provider = #{provider}
            """)
    int updateCredentialsByWorkspaceAndProvider(
            @Param("workspaceId") UUID workspaceId,
            @Param("provider") String provider,
            @Param("authMode") String authMode,
            @Param("encryptedCredentials") String encryptedCredentials,
            @Param("maskedHint") String maskedHint,
            @Param("externalWorkspaceName") String externalWorkspaceName,
            @Param("defaultParentPageId") String defaultParentPageId,
            @Param("updatedAt") Instant updatedAt
    );

    @Delete("""
            DELETE FROM workspace_integrations
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND provider = #{provider}
            """)
    int deleteByWorkspaceAndProvider(
            @Param("workspaceId") UUID workspaceId,
            @Param("provider") String provider
    );
}
