package com.familybudget.repository.jdbc;

import com.familybudget.repository.BudgetStore;

import com.familybudget.model.Budget;
import com.familybudget.model.Budget.*;
import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

public final class BudgetRepository implements BudgetStore.Ledger {
    private final Connection connection;
    public BudgetRepository(Connection connection) { this.connection=connection; }

    private int change(String sql, Object... args) throws SQLException {
        try (PreparedStatement p = connection.prepareStatement(sql)) {
            for (int i=0; i<args.length; i++) p.setObject(i+1,args[i]);
            return p.executeUpdate();
        }
    }
    private static Long id(ResultSet r,String col) throws SQLException {
        long value=r.getLong(col);
        return r.wasNull() ? null : value;
    }
    private static Party party(ResultSet r,String col) throws SQLException {
        String name=r.getString(col+"_name");
        return name==null ? null : new Party(id(r,col+"_id"),name);
    }
    private static BigDecimal money(ResultSet r,String col) throws SQLException {
        return BigDecimal.valueOf(r.getLong(col),2);
    }
    public Budget read() throws SQLException {
        Settings settings=null;
        List<Member> members=new ArrayList<>();
        List<Category> categories=new ArrayList<>();
        List<Entry> entries=new ArrayList<>();
        try (Statement s=connection.createStatement()) {
            try (var r=s.executeQuery("SELECT * FROM app_settings")) {
                if (r.next()) settings=new Settings(Mode.valueOf(r.getString("budget_mode")),r.getString("currency_code"),
                    money(r,"initial_balance"),r.getBoolean("currency_locked"));
            }
            try (var r=s.executeQuery("SELECT * FROM participants ORDER BY name,id")) {
                while(r.next()) members.add(new Member(r.getLong("id"),r.getString("name"),money(r,"initial_balance")));
            }
            try (var r=s.executeQuery("SELECT * FROM categories ORDER BY type,name,id")) {
                while(r.next()) categories.add(new Category(r.getLong("id"),r.getString("name"),
                    Type.valueOf(r.getString("type")),id(r,"parent_id")));
            }
            try (var r=s.executeQuery("SELECT * FROM transactions ORDER BY operation_date DESC,id DESC")) {
                while(r.next()) entries.add(new Entry(r.getLong("id"),Type.valueOf(r.getString("operation_type")),
                    money(r,"amount"),LocalDate.parse(r.getString("operation_date")),id(r,"category_id"),
                    party(r,"participant"),party(r,"sender"),party(r,"receiver"),r.getString("comment")));
            }
        }
        return new Budget(settings,List.copyOf(members),List.copyOf(categories),List.copyOf(entries));
    }

    public void settings(Mode mode,String currency,long initial) throws SQLException {
        change("INSERT INTO app_settings(id,budget_mode,currency_code,initial_balance) VALUES(1,?,?,?)",
            mode.name(),currency,initial);
    }
    public boolean changeCurrency(String currency) throws SQLException {
        return change("UPDATE app_settings SET currency_code=? WHERE currency_locked=0",currency)==1;
    }
    public void defaultCategories() throws SQLException {
        change("""
            INSERT INTO categories(name,type,is_default) VALUES ('Зарплата','INCOME',1),
            ('Прочие доходы','INCOME',1),('Продукты','EXPENSE',1),('Транспорт','EXPENSE',1)
            """);
    }
    public void addMember(String name,long initial) throws SQLException {
        change("INSERT INTO participants(name,initial_balance) VALUES(?,?)",name,initial);
    }
    public boolean renameMember(long id,String name) throws SQLException {
        return change("UPDATE participants SET name=? WHERE id=?",name,id)==1;
    }
    public void deleteMember(long id) throws SQLException {
        change("DELETE FROM participants WHERE id=?",id);
    }
    public void addCategory(String name,Type type,Long parent) throws SQLException {
        change("INSERT INTO categories(name,type,parent_id) VALUES(?,?,?)",name,type.name(),parent);
    }
    public void renameCategory(long id,String name) throws SQLException {
        change("UPDATE categories SET name=? WHERE id=?",name,id);
    }
    public void deleteCategoryEntries(long id) throws SQLException {
        change("DELETE FROM transactions WHERE category_id=?",id);
    }
    public void moveEntries(long source,long target) throws SQLException {
        change("UPDATE transactions SET category_id=?,updated_at=CURRENT_TIMESTAMP WHERE category_id=?",target,source);
    }
    public void deleteCategory(long id) throws SQLException {
        change("DELETE FROM categories WHERE id=?",id);
    }
    public void deleteEntry(long id) throws SQLException {
        change("DELETE FROM transactions WHERE id=?",id);
    }
    private static Long id(Party p) { return p==null ? null : p.id(); }
    private static String label(Party p) { return p==null ? null : p.name(); }

    public void saveEntry(Entry e,long amount,boolean insert) throws SQLException {
        if (insert) {
            change("""
                INSERT INTO transactions(operation_type,amount,operation_date,category_id,participant_id,participant_name,
                sender_id,sender_name,receiver_id,receiver_name,comment) VALUES(?,?,?,?,?,?,?,?,?,?,?)
                """,e.type().name(),amount,e.date().toString(),e.category(),id(e.member()),label(e.member()),
                id(e.sender()),label(e.sender()),id(e.receiver()),label(e.receiver()),e.comment());
            change("UPDATE app_settings SET currency_locked=1");
        } else {
            change("""
                UPDATE transactions SET amount=?,operation_date=?,category_id=?,participant_id=?,participant_name=?,
                sender_id=?,sender_name=?,receiver_id=?,receiver_name=?,comment=?,updated_at=CURRENT_TIMESTAMP WHERE id=?
                """,amount,e.date().toString(),e.category(),id(e.member()),label(e.member()),id(e.sender()),
                label(e.sender()),id(e.receiver()),label(e.receiver()),e.comment(),e.id());
        }
    }
}
