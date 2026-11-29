package com.learningos.identity.mapper;

import com.learningos.common.mybatis.UuidTypeHandler;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;

import java.util.UUID;

@Mapper
public interface UserMapper {

    class UserRow {
        private UUID id;
        private String email;
        private String displayName;

        public UUID getId() {
            return id;
        }

        public void setId(UUID id) {
            this.id = id;
        }

        public String getEmail() {
            return email;
        }

        public void setEmail(String email) {
            this.email = email;
        }

        public String getDisplayName() {
            return displayName;
        }

        public void setDisplayName(String displayName) {
            this.displayName = displayName;
        }
    }

    @Insert("""
            INSERT INTO users (id, email, display_name, created_at, updated_at)
            VALUES (
                #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{email},
                #{displayName},
                NOW(),
                NOW()
            )
            ON CONFLICT (id) DO NOTHING
            """)
    int insertIfAbsent(
            @Param("id") UUID id,
            @Param("email") String email,
            @Param("displayName") String displayName
    );

    @Select("""
            SELECT id, email, display_name
            FROM users
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    @Results({
            @Result(column = "id", property = "id", typeHandler = UuidTypeHandler.class),
            @Result(column = "email", property = "email"),
            @Result(column = "display_name", property = "displayName")
    })
    UserRow findById(@Param("id") UUID id);
}
