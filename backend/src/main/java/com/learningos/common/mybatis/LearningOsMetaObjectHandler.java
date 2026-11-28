package com.learningos.common.mybatis;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.learningos.common.id.UuidV7IdentifierGenerator;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Automatically fills UUID v7 primary keys (when null on insert), {@code createdAt} on insert,
 * and {@code updatedAt} on both insert and update.
 */
@Component
public class LearningOsMetaObjectHandler implements MetaObjectHandler {

    private final UuidV7IdentifierGenerator idGenerator;

    public LearningOsMetaObjectHandler(UuidV7IdentifierGenerator idGenerator) {
        this.idGenerator = idGenerator;
    }

    @Override
    public void insertFill(MetaObject metaObject) {
        if (metaObject.hasSetter("id")
                && UUID.class.equals(metaObject.getSetterType("id"))
                && getFieldValByName("id", metaObject) == null) {
            setFieldValByName("id", idGenerator.generateUuid(), metaObject);
        }

        Instant now = Instant.now();
        fillTimestampIfNull(metaObject, "createdAt", now);
        fillTimestampIfNull(metaObject, "updatedAt", now);
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        // Always overwrite updatedAt on update (even when entity was loaded with an existing timestamp).
        overwriteTimestamp(metaObject, "updatedAt", Instant.now());
    }

    private void fillTimestampIfNull(MetaObject metaObject, String fieldName, Instant now) {
        if (!metaObject.hasSetter(fieldName) || getFieldValByName(fieldName, metaObject) != null) {
            return;
        }
        Class<?> setterType = metaObject.getSetterType(fieldName);
        if (Instant.class.equals(setterType)) {
            setFieldValByName(fieldName, now, metaObject);
        } else if (OffsetDateTime.class.equals(setterType)) {
            setFieldValByName(fieldName, now.atOffset(ZoneOffset.UTC), metaObject);
        }
    }

    private void overwriteTimestamp(MetaObject metaObject, String fieldName, Instant now) {
        if (!metaObject.hasSetter(fieldName)) {
            return;
        }
        Class<?> setterType = metaObject.getSetterType(fieldName);
        if (Instant.class.equals(setterType)) {
            setFieldValByName(fieldName, now, metaObject);
        } else if (OffsetDateTime.class.equals(setterType)) {
            setFieldValByName(fieldName, now.atOffset(ZoneOffset.UTC), metaObject);
        }
    }
}
