package com.example.demo.bootstrap;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Upgrade the original H2 native ENUM without replacing notifications or read receipts. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class H2NotificationSchemaInitializer implements CommandLineRunner {
    private final JdbcTemplate jdbc;
    public H2NotificationSchemaInitializer(JdbcTemplate jdbc){this.jdbc=jdbc;}
    @Override public void run(String... args){
        Boolean h2=jdbc.execute((ConnectionCallback<Boolean>) connection -> "H2".equals(connection.getMetaData().getDatabaseProductName()));
        if(!Boolean.TRUE.equals(h2))return;
        var columns=jdbc.query("""
                SELECT DATA_TYPE, CHARACTER_MAXIMUM_LENGTH FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_SCHEMA=CURRENT_SCHEMA() AND TABLE_NAME='APP_NOTIFICATIONS' AND COLUMN_NAME='KIND'
                """,(rs,row)->new Column(rs.getString(1),rs.getLong(2)));
        if(columns.isEmpty())return;
        var column=columns.getFirst();
        if(!"CHARACTER VARYING".equals(column.type()) || column.length()<64)
            jdbc.execute("ALTER TABLE app_notifications ALTER COLUMN kind VARCHAR(64)");
    }
    private record Column(String type,long length){}
}
