package com.familybudget.service;

import com.familybudget.model.Budget;
import com.familybudget.model.Budget.*;
import com.familybudget.repository.*;
import com.familybudget.repository.jdbc.BudgetRepository;
import org.sqlite.SQLiteConnection;
import org.sqlite.SQLiteConfig;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

public final class BudgetFiles {
    private final Database db;
    public BudgetFiles(Database db) { this.db=db; }
    private void checkPath(Path other) throws IOException {
        if (Files.exists(other) && Files.isSameFile(other,db.file()))
            throw new IOException("Выберите файл, отличный от рабочей базы.");
        Path path=canonicalLocation(other);
        Path database=db.file().toRealPath();
        for(String suffix:List.of("-wal","-shm","-journal")) {
            Path sidecar=Path.of(database+suffix);
            if(path.equals(sidecar) || (Files.exists(path) && Files.exists(sidecar) && Files.isSameFile(path,sidecar)))
                throw new IOException("Выбран служебный файл базы.");
        }
    }
    private static Path canonicalLocation(Path path) throws IOException {
        if (Files.exists(path)) return path.toRealPath();
        Path absolute=path.toAbsolutePath().normalize();
        return absolute.getParent().toRealPath().resolve(absolute.getFileName());
    }
    private static Path temporary(Path target) throws IOException {
        return Files.createTempFile(target.toAbsolutePath().getParent(),".familybudget-",".tmp");
    }
    private static void publish(Path temp,Path target) throws IOException {
        Files.move(temp,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    }
    public void export(Path target,Budget b,LocalDate from,LocalDate until) throws IOException {
        checkPath(target);
        var entries=Reports.filter(b,from,until,null,null,null);
        Path temp=temporary(target);
        try {
            try(var out=Files.newBufferedWriter(temp,StandardCharsets.UTF_8)) {
                out.write('\ufeff');
                row(out,"Дата","Тип","Категория","Сумма","Участник","Комментарий","Отправитель","Получатель");
                for(Entry e:entries) row(out,e.date().toString(),e.type().toString(),textCell(b.categoryPath(e.category())),
                    e.amount().toPlainString().replace('.',','),textCell(name(e.member())),textCell(e.comment()),
                    textCell(name(e.sender())),textCell(name(e.receiver())));
            }
            publish(temp,target);
        } finally { Files.deleteIfExists(temp); }
    }
    private static String name(Party p) { return p==null ? "" : p.name(); }
    static String textCell(String value) {
        String leading=value.stripLeading();
        if (value.startsWith("\t") || value.startsWith("\r") || value.startsWith("\n")
            || (!leading.isEmpty() && "=+-@＝＋－＠".indexOf(leading.charAt(0))>=0)) return "'"+value;
        return value;
    }
    private static void row(Writer out,String... fields) throws IOException {
        var line=new StringJoiner(";");
        for(String text:fields) line.add("\""+text.replace("\"","\"\"")+"\"");
        out.write(line+"\r\n");
    }
    private static void snapshot(Connection source,Path dest) throws SQLException {
        int result=source.unwrap(SQLiteConnection.class).getDatabase().backup("main",dest.toString(),null);
        if(result!=0) throw new SQLException("Ошибка создания снимка SQLite: "+result);
    }
    public void backup(Path target) throws IOException,SQLException {
        checkPath(target);
        Path temp=temporary(target);
        try {
            try(Connection source=db.open()) { snapshot(source,temp); }
            publish(temp,target);
        } finally { Files.deleteIfExists(temp); }
    }
    public Budget reset(Budget expected,Path backup) throws SQLException,IOException {
        if(backup!=null) checkPath(backup);
        return db.transaction(c -> {
            if(backup!=null) {
                try(var copy=readOnly(backup)) {
                    if(!validateCopy(c,copy).equals(expected))
                        throw new SQLException("Копия не совпадает с бюджетом. Сброс отменён.");
                }
            }
            // Сверяем подтверждённый снимок уже под блокировкой записи.
            try(var s=c.createStatement()) {
                if(Database.number(s,"PRAGMA application_id")!=Database.APPLICATION_ID ||
                   Database.number(s,"PRAGMA user_version")!=1 || expected.settings()==null ||
                   !new BudgetRepository(c).read().equals(expected))
                    throw new SQLException("Бюджет изменился. Откройте его заново перед сбросом.");
                s.executeUpdate("DELETE FROM transactions");
                s.executeUpdate("DELETE FROM categories");
                s.executeUpdate("DELETE FROM participants");
                s.executeUpdate("DELETE FROM app_settings");
                s.executeUpdate("DELETE FROM sqlite_sequence WHERE name IN ('transactions','categories','participants')");
            }
            var empty=new BudgetRepository(c).read();
            if(empty.settings()!=null || !empty.members().isEmpty() ||
               !empty.categories().isEmpty() || !empty.entries().isEmpty())
                throw new SQLException("Не удалось очистить все данные. Сброс отменён.");
            return empty;
        });
    }
    private static Map<String,String> schema(Connection c) throws SQLException {
        var schema=new TreeMap<String,String>();
        try(var s=c.createStatement();var r=s.executeQuery("SELECT name,sql FROM sqlite_schema WHERE name NOT LIKE 'sqlite_%'")) {
            while(r.next()) schema.put(r.getString(1),r.getString(2));
        }
        return schema;
    }
    private static Connection readOnly(Path file) throws SQLException {
        SQLiteConfig config=new SQLiteConfig();
        config.setReadOnly(true);
        return DriverManager.getConnection("jdbc:sqlite:"+file,config.toProperties());
    }
    private static void validateEntries(Budget budget) throws SQLException {
        if(!budget.entries().isEmpty() && !budget.settings().currencyLocked())
            throw new SQLException("В копии не зафиксирована валюта после первой операции.");
        for(Entry entry:budget.entries()) {
            if(entry.category()!=null && budget.category(entry.category()).type()!=entry.type())
                throw new SQLException("Неверный тип категории операции.");
        }
    }
    private static Budget validateCopy(Connection live,Connection copy) throws SQLException {
        try(var s=copy.createStatement()) {
            if(Database.number(s,"PRAGMA application_id")!=Database.APPLICATION_ID ||
               Database.number(s,"PRAGMA user_version")!=1 || !schema(live).equals(schema(copy)))
                throw new SQLException("Формат копии FamilyBudget не распознан.");
            try(var r=s.executeQuery("PRAGMA integrity_check")) {
                if(!r.next() || !"ok".equals(r.getString(1))) throw new SQLException("Нарушена целостность копии.");
            }
            try(var r=s.executeQuery("PRAGMA foreign_key_check")) {
                if(r.next()) throw new SQLException("В копии нарушены связи между записями.");
            }
            Budget b=new BudgetRepository(copy).read();
            if(b.settings()==null) throw new SQLException("В копии отсутствуют настройки бюджета.");
            for(Category c:b.categories()) if(c.parent()!=null) {
                var parent=b.category(c.parent());
                if(parent.parent()!=null || parent.type()!=c.type()) throw new SQLException("Нарушена иерархия категорий.");
            }
            validateEntries(b);
            return b;
        }
    }
    public void restore(Path source) throws IOException,SQLException {
        checkPath(source);
        if(!Files.isRegularFile(source)) throw new IOException("Файл копии не найден.");
        Path temp=Files.createTempFile("familybudget-restore-",".db");
        try {
            try(var in=readOnly(source)) { snapshot(in,temp); }
            try(var live=db.open(); var copy=readOnly(temp)) {
                validateCopy(live,copy);
                int result=live.unwrap(SQLiteConnection.class).getDatabase().restore("main",temp.toString(),null);
                if(result!=0) throw new SQLException("Ошибка восстановления SQLite: "+result);
            }
        } finally { Files.deleteIfExists(temp); }
    }
}
