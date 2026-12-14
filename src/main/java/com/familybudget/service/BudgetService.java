package com.familybudget.service;

import com.familybudget.model.Budget;
import com.familybudget.model.Budget.*;
import com.familybudget.repository.*;
import java.math.BigDecimal;
import java.sql.*;
import java.util.*;

public final class BudgetService {
    public static final List<String> CURRENCIES = List.of("RUB","EUR","USD");
    private final BudgetStore db;
    public BudgetService(BudgetStore db) { this.db=db; }
    public Budget read() throws SQLException { return db.withLedger(BudgetStore.Ledger::read); }

    static void require(boolean valid, String message) {
        if (!valid) throw new IllegalArgumentException(message);
    }
    static String name(String value) {
        require(value!=null,"Введите название или имя.");
        String trimmed=value.replaceAll("^[\\p{javaWhitespace}\\p{Z}]+|[\\p{javaWhitespace}\\p{Z}]+$", "");
        require(trimmed.codePoints().anyMatch(cp -> !Character.isISOControl(cp) && Character.getType(cp)!=Character.FORMAT),
            "Введите название или имя.");
        require(trimmed.codePoints().noneMatch(Character::isISOControl),"В имени или названии есть управляющие символы.");
        return trimmed;
    }
    static long minor(BigDecimal value) {
        require(value!=null,"Введите сумму.");
        try { return value.movePointRight(2).longValueExact(); }
        catch (ArithmeticException e) { throw new IllegalArgumentException("Сумма вне диапазона или содержит доли копейки.",e); }
    }
    private static long opening(BigDecimal amount) {
        long value=minor(amount);
        require(value>=0,"Начальный остаток должен быть неотрицательным.");
        return value;
    }
    private static void currency(String code) { require(code!=null && CURRENCIES.contains(code),"Выберите валюту."); }

    public void setup(Mode mode,String code,BigDecimal family,List<Opening> members) throws SQLException {
        require(mode!=null && !members.isEmpty(),"Выберите режим и добавьте хотя бы одного участника.");
        currency(code);
        db.withLedger(c -> {
            require(c.read().settings()==null,"Настройка уже завершена.");
            c.settings(mode,code,mode==Mode.COMMON ? opening(family) : 0L);
            Set<String> names=new HashSet<>();
            for (Opening m:members) {
                String label=name(m.name());
                require(names.add(label),"Имена участников должны различаться.");
                c.addMember(label,
                    mode==Mode.SEPARATE ? opening(m.amount()) : 0L);
            }
            c.defaultCategories();
            return null;
        });
    }
    public void setCurrency(String code) throws SQLException {
        currency(code);
        db.withLedger(c -> {
            require(c.changeCurrency(code),
                "После первой операции валюта зафиксирована.");
            return null;
        });
    }
    public void member(Long id,String value,BigDecimal initial) throws SQLException {
        String label=name(value);
        db.withLedger(c -> {
            Budget b=c.read();
            require(b.settings()!=null,"Завершите настройку бюджета.");
            require(b.members().stream().noneMatch(m -> m.name().equals(label) && !Objects.equals(m.id(),id)),
                "Участник с таким именем уже существует.");
            if (id==null) c.addMember(
                label,b.settings().mode()==Mode.SEPARATE ? opening(initial) : 0L);
            else require(c.renameMember(id,label),"Участник удалён.");
            return null;
        });
    }
    public void removeMember(long id) throws SQLException {
        db.withLedger(c -> { c.deleteMember(id); return null; });
    }
    public void category(Long id,String value,Type type,Long parent) throws SQLException {
        String label=name(value);
        require(type==Type.INCOME || type==Type.EXPENSE,"Укажите тип категории.");
        db.withLedger(c -> {
            Budget b=c.read();
            if (parent!=null) {
                Category root=b.category(parent);
                require(root.type()==type && root.parent()==null && !parent.equals(id),"Недопустимая родительская категория.");
            }
            require(b.categories().stream().noneMatch(x -> x.type()==type && Objects.equals(x.parent(),parent)
                && x.name().equals(label) && !Objects.equals(x.id(),id)),"Такая категория уже существует.");
            if (id==null) c.addCategory(label,type,parent);
            else {
                Category old=b.category(id);
                require(old.type()==type && Objects.equals(old.parent(),parent),"При переименовании сохраняются тип и уровень.");
                c.renameCategory(id,label);
            }
            return null;
        });
    }
    public void removeCategory(long id,Long destination) throws SQLException {
        db.withLedger(c -> {
            Budget b=c.read();
            Category old=b.category(id);
            if (destination==null) c.deleteCategoryEntries(id);
            else {
                require(destination!=id && b.category(destination).type()==old.type(),"Выберите другую категорию того же типа.");
                c.moveEntries(id,destination);
            }
            c.deleteCategory(id);
            return null;
        });
    }
}
