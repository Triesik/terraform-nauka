package dev.tfcourse;

import dev.tfcourse.App.Note;
import dev.tfcourse.App.NoteStore;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

final class PostgresNoteStore implements NoteStore {

    private static final int CONNECT_ATTEMPTS = 30;

    private final Config config;

    private PostgresNoteStore(Config config) {
        this.config = config;
    }

    static PostgresNoteStore connect(Config config) {
        PostgresNoteStore store = new PostgresNoteStore(config);
        for (int attempt = 1; ; attempt++) {
            try (Connection c = store.open(); Statement s = c.createStatement()) {
                s.execute("""
                        CREATE TABLE IF NOT EXISTS notes (
                            id         BIGSERIAL PRIMARY KEY,
                            text       TEXT        NOT NULL,
                            created_at TIMESTAMPTZ NOT NULL DEFAULT now()
                        )""");
                App.log("Connected to PostgreSQL at %s", config.jdbcUrl());
                return store;
            } catch (SQLException e) {
                if (attempt >= CONNECT_ATTEMPTS) {
                    throw new IllegalStateException("Could not connect to " + config.jdbcUrl(), e);
                }
                App.log("Waiting for PostgreSQL at %s (attempt %d/%d): %s",
                        config.jdbcUrl(), attempt, CONNECT_ATTEMPTS, e.getMessage());
                sleep();
            }
        }
    }

    private Connection open() throws SQLException {
        return DriverManager.getConnection(config.jdbcUrl(), config.dbUser(), config.dbPassword());
    }

    @Override
    public String kind() {
        return "postgres";
    }

    @Override
    public boolean healthy() {
        try (Connection c = open()) {
            return c.isValid(2);
        } catch (SQLException e) {
            return false;
        }
    }

    @Override
    public List<Note> all() throws SQLException {
        try (Connection c = open();
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT id, text, created_at FROM notes ORDER BY id")) {
            List<Note> notes = new ArrayList<>();
            while (rs.next()) {
                notes.add(new Note(rs.getLong(1), rs.getString(2), rs.getTimestamp(3).toInstant()));
            }
            return notes;
        }
    }

    @Override
    public Note add(String text) throws SQLException {
        try (Connection c = open();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO notes (text) VALUES (?) RETURNING id, text, created_at")) {
            ps.setString(1, text);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return new Note(rs.getLong(1), rs.getString(2), rs.getTimestamp(3).toInstant());
            }
        }
    }

    private static void sleep() {
        try {
            Thread.sleep(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
