package ru.itmo.fuel.config;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import org.postgresql.util.PGobject;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;

/** Значения перечислимых типов и jsonb PostgreSQL в ответах API передаются строкой. */
@Configuration
public class JsonConfig {

    @Bean
    public SimpleModule pgObjectModule() {
        SimpleModule module = new SimpleModule();
        module.addSerializer(PGobject.class, new StdSerializer<>(PGobject.class) {
            @Override
            public void serialize(PGobject value, JsonGenerator gen, SerializerProvider provider) throws IOException {
                gen.writeString(value.getValue());
            }
        });
        return module;
    }
}
