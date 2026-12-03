package ru.sklad.app.config;

import org.springframework.stereotype.Component;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;

/** NULL marks rows predating the publication opt-in. Never overwrite an explicit choice. */
@Component
public class CatalogPublicationMigration implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    public CatalogPublicationMigration(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    public void run(ApplicationArguments arguments) {
        jdbc.update("update shops set public_catalog_enabled = case when id = 2 then true else false end where public_catalog_enabled is null");
    }
}
