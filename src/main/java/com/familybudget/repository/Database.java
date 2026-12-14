package com.familybudget.repository;

import com.familybudget.repository.jdbc.BudgetRepository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.attribute.PosixFilePermissions;
import java.nio.file.Path;
import java.sql.*;
import java.util.Objects;
import org.sqlite.SQLiteConfig;

public final class Database implements BudgetStore {
    public static final int APPLICATION_ID = 1178751559;
    private final Path file;

    public Database(Path file) { this.file = file.toAbsolutePath().normalize(); }
    public Path file() { return file; }

    @FunctionalInterface
    public interface Work<T> { T run(Connection c) throws SQLException; }

    public Connection open() throws SQLException {
        SQLiteConfig config = new SQLiteConfig();
        config.enforceForeignKeys(true);
        config.setBusyTimeout(5000);
        config.setTransactionMode(SQLiteConfig.TransactionMode.IMMEDIATE);
        return DriverManager.getConnection("jdbc:sqlite:" + file, config.toProperties());
    }

    public <T> T transaction(Work<T> work) throws SQLException {
        try (Connection c = open()) {
            c.setAutoCommit(false);
            try {
                T value = work.run(c);
                c.commit();
                return value;
            } catch (SQLException | RuntimeException e) {
                try { c.rollback(); }
                catch (SQLException rollbackError) { e.addSuppressed(rollbackError); }
                throw e;
            }
        }
    }

    public <T> T withLedger(BudgetStore.Work<T> work) throws SQLException {
        return transaction(c -> work.run(new BudgetRepository(c)));
    }

    public void initialize() throws SQLException, IOException {
        boolean posix=file.getFileSystem().supportedFileAttributeViews().contains("posix");
        if (posix) {
            Files.createDirectories(file.getParent(),PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
            try {
                Files.createFile(file,PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
            } catch (FileAlreadyExistsException ignored) {
                // SQLite откроет существующую базу
            }
        } else {
            Files.createDirectories(file.getParent());
        }
        String schema;
        try (var stream = Objects.requireNonNull(getClass().getResourceAsStream("/schema.sql"))) {
            schema = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        transaction(c -> {
            try (Statement s = c.createStatement()) {
                if (number(s,"PRAGMA application_id")==APPLICATION_ID && number(s,"PRAGMA user_version")==1)
                    return null;
                if (number(s,"SELECT count(*) FROM sqlite_schema")!=0 || number(s,"PRAGMA user_version")!=0)
                    throw new SQLException("Неподдерживаемая база данных.");
                for (String command : schema.split(";")) if (!command.isBlank()) s.execute(command);
            }
            return null;
        });
    }

    public static long number(Statement s, String query) throws SQLException {
        try (ResultSet r = s.executeQuery(query)) { r.next(); return r.getLong(1); }
    }
}
