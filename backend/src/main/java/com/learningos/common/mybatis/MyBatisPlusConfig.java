package com.learningos.common.mybatis;

import com.learningos.common.id.UuidV7IdentifierGenerator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MyBatisPlusConfig {

    @Bean
    public UuidV7IdentifierGenerator uuidV7IdentifierGenerator() {
        return new UuidV7IdentifierGenerator();
    }
}
