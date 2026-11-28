package com.learningos.common.id;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.fasterxml.uuid.Generators;
import com.fasterxml.uuid.impl.TimeBasedEpochGenerator;

import java.util.UUID;

/**
 * Generates RFC 9562 UUID v7 values in Java for PostgreSQL native uuid primary keys.
 * Uses JUG's monotonic TimeBasedEpochGenerator so values generated within the same millisecond stay ordered.
 */
public class UuidV7IdentifierGenerator implements IdentifierGenerator {

    private final TimeBasedEpochGenerator generator;

    public UuidV7IdentifierGenerator() {
        this.generator = Generators.timeBasedEpochGenerator();
    }

    public UUID generateUuid() {
        return generator.generate();
    }

    @Override
    public Number nextId(Object entity) {
        throw new UnsupportedOperationException("Numeric IDs are not used; use UUID v7 via generateUuid() or nextUUID()");
    }

    @Override
    public String nextUUID(Object entity) {
        return generateUuid().toString();
    }
}
