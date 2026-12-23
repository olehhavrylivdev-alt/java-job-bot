package dev.jobbot.core;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class CoreServiceApplication {

    public static void main(String[] args) {
        // Servers work in UTC. It also matters for the database: the JDBC driver sends the JVM zone to
        // PostgreSQL, and postgres:18 rejects legacy names such as Europe/Kiev.
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(CoreServiceApplication.class, args);
    }
}
