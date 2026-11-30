package com.readnest.config;

import jakarta.persistence.Entity;
import org.hibernate.boot.Metadata;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.mapping.Column;
import org.hibernate.mapping.Table;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.orm.jpa.hibernate.SpringImplicitNamingStrategy;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.type.filter.AnnotationTypeFilter;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The PostgreSQL tables (Flyway files in db/migration/postgresql) must match the Java entities exactly,
 * or the server refuses to start (ddl-auto=validate). This test compares them WITHOUT a database, so it also
 * runs on a laptop: change an entity, forget the migration, and this test tells you which column is missing.
 */
@DisplayName("PostgreSQL migrations match the entities (SCL)")
class PostgresSchemaTest {

    @Test
    @DisplayName("TC-SCL-011 · Every entity table and column exists in the PostgreSQL migrations with the same type")
    void migrationsMatchEntities() throws Exception {
        Map<String, String> expected = fromEntities();
        Map<String, String> actual = fromMigrations();
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, String> e : expected.entrySet()) {
            String have = actual.get(e.getKey());
            if (have == null) problems.add("missing in migrations: " + e.getKey() + " " + e.getValue());
            else if (!have.equals(e.getValue())) problems.add("type differs: " + e.getKey() + " entity=" + e.getValue() + " migration=" + have);
        }
        for (String k : actual.keySet()) if (!expected.containsKey(k)) problems.add("in migrations but not in any entity: " + k);
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    /** table.column -> SQL type, as Hibernate would create them on PostgreSQL. */
    private static Map<String, String> fromEntities() throws Exception {
        StandardServiceRegistry reg = new StandardServiceRegistryBuilder()
                .applySetting("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect")
                .applySetting("hibernate.boot.allow_jdbc_metadata_access", "false")
                .applySetting("hibernate.physical_naming_strategy", new CamelCaseToUnderscoresNamingStrategy())
                .applySetting("hibernate.implicit_naming_strategy", new SpringImplicitNamingStrategy())
                .build();
        try {
            MetadataSources sources = new MetadataSources(reg);
            ClassPathScanningCandidateComponentProvider scan = new ClassPathScanningCandidateComponentProvider(false);
            scan.addIncludeFilter(new AnnotationTypeFilter(Entity.class));
            for (BeanDefinition d : scan.findCandidateComponents("com.readnest")) sources.addAnnotatedClass(Class.forName(d.getBeanClassName()));
            Metadata md = sources.buildMetadata();
            Map<String, String> out = new TreeMap<>();
            for (Table t : md.collectTableMappings()) {
                for (Column c : t.getColumns()) out.put(t.getName() + "." + c.getName(), norm(c.getSqlType(md)));
            }
            return out;
        } finally {
            StandardServiceRegistryBuilder.destroy(reg);
        }
    }

    private static Map<String, String> fromMigrations() throws Exception {
        Map<String, String> out = new TreeMap<>();
        Pattern table = Pattern.compile("create table (\\w+) \\((.*?)\\n\\);", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
        Pattern col = Pattern.compile("^\\s*(\\w+)\\s+([a-z]+(?:\\s+precision)?(?:\\(\\d+\\))?)", Pattern.CASE_INSENSITIVE);
        for (Resource r : new PathMatchingResourcePatternResolver().getResources("classpath:db/migration/postgresql/*.sql")) {
            String sql = new String(r.getInputStream().readAllBytes(), StandardCharsets.UTF_8).replaceAll("--[^\\n]*", "");
            Matcher m = table.matcher(sql);
            while (m.find()) {
                for (String line : m.group(2).split("\\n")) {
                    Matcher c = col.matcher(line);
                    if (!c.find() || c.group(1).equalsIgnoreCase("constraint")) continue;
                    out.put(m.group(1) + "." + c.group(1), norm(c.group(2)));
                }
            }
        }
        return out;
    }

    private static String norm(String type) {
        String t = type.toLowerCase().replace(" ", "");
        if (t.equals("doubleprecision") || t.equals("float8")) return "float(53)";
        if (t.equals("int") || t.equals("int4")) return "integer";
        if (t.equals("int8")) return "bigint";
        return t;
    }
}
