package dev.tfcourse;

record Config(
        int port,
        String version,
        String environment,
        String greeting,
        String dbHost,
        int dbPort,
        String dbName,
        String dbUser,
        String dbPassword) {

    static Config fromEnv() {
        return new Config(
                Integer.parseInt(env("PORT", "8080")),
                env("APP_VERSION", "dev"),
                env("APP_ENV", "local"),
                env("GREETING", "Hello from the Terraform course!"),
                env("DB_HOST", ""),
                Integer.parseInt(env("DB_PORT", "5432")),
                env("DB_NAME", "notes"),
                env("DB_USER", "notes"),
                env("DB_PASSWORD", ""));
    }

    boolean dbConfigured() {
        return !dbHost.isBlank();
    }

    String jdbcUrl() {
        return "jdbc:postgresql://%s:%d/%s".formatted(dbHost, dbPort, dbName);
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}
