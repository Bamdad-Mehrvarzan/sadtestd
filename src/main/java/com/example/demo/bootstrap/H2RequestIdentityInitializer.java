package com.example.demo.bootstrap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class H2RequestIdentityInitializer implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(H2RequestIdentityInitializer.class);
    private final JdbcTemplate jdbc;

    public H2RequestIdentityInitializer(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public void run(String... args) {
        Boolean h2 = jdbc.execute((ConnectionCallback<Boolean>) connection ->
                "H2".equals(connection.getMetaData().getDatabaseProductName()));
        if (!Boolean.TRUE.equals(h2)) return;
        var bases = jdbc.query("""
                SELECT IDENTITY_BASE FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_SCHEMA = CURRENT_SCHEMA() AND TABLE_NAME = 'SERVICE_REQUESTS'
                  AND COLUMN_NAME = 'ID' AND IS_IDENTITY = 'YES'
                """, (rs, row) -> rs.getObject(1, Long.class));
        if (bases.isEmpty()) return;
        Long max = jdbc.queryForObject("SELECT MAX(id) FROM service_requests", Long.class);
        if (max == null) return;
        Long base = bases.getFirst();
        if (base == null) throw new IllegalStateException("Contatore ID richieste esaurito.");
        if (base <= max) {
            long next = Math.addExact(max, 1L);
            jdbc.execute("ALTER TABLE service_requests ALTER COLUMN id RESTART WITH " + next);
            log.info("Contatore richieste H2 riallineato da {} a {}. ID esistenti invariati.", base, next);
        }
    }
}
