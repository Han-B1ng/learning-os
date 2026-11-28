package com.learningos.identity.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.UUID;

@Mapper
public interface UserMapper {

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
}
