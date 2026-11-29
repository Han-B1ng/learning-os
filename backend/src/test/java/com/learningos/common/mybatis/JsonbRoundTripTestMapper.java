package com.learningos.common.mybatis;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;

import java.util.Map;
import java.util.UUID;

@Mapper
public interface JsonbRoundTripTestMapper {

    @Insert("""
            INSERT INTO tasks (id, workspace_id, task_number, title, status_id, custom_fields)
            VALUES (
                #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                1,
                #{title},
                #{statusId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{customFields, typeHandler=com.learningos.common.mybatis.JsonbTypeHandler}
            )
            """)
    int insertTaskWithCustomFields(
            @Param("id") UUID id,
            @Param("workspaceId") UUID workspaceId,
            @Param("title") String title,
            @Param("statusId") UUID statusId,
            @Param("customFields") Map<String, Object> customFields
    );

    @Select("SELECT id, custom_fields FROM tasks WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}")
    @Results({
            @Result(column = "id", property = "id", typeHandler = UuidTypeHandler.class),
            @Result(column = "custom_fields", property = "customFields", typeHandler = JsonbTypeHandler.class)
    })
    TaskCustomFieldsRow findById(@Param("id") UUID id);

    class TaskCustomFieldsRow {
        private UUID id;
        private Map<String, Object> customFields;

        public UUID getId() {
            return id;
        }

        public void setId(UUID id) {
            this.id = id;
        }

        public Map<String, Object> getCustomFields() {
            return customFields;
        }

        public void setCustomFields(Map<String, Object> customFields) {
            this.customFields = customFields;
        }
    }
}
