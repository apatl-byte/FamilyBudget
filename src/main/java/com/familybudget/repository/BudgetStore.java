package com.familybudget.repository;

import com.familybudget.model.Budget;
import com.familybudget.model.Budget.*;
import java.sql.SQLException;

/** Operations performed together in one budget transaction. */
public interface BudgetStore {
    @FunctionalInterface
    interface Work<T> { T run(Ledger ledger) throws SQLException; }
    <T> T withLedger(Work<T> work) throws SQLException;

    interface Ledger {
        Budget read() throws SQLException;
        void settings(Mode mode,String currency,long initial) throws SQLException;
        boolean changeCurrency(String currency) throws SQLException;
        void defaultCategories() throws SQLException;
        void addMember(String name,long initial) throws SQLException;
        boolean renameMember(long id,String name) throws SQLException;
        void deleteMember(long id) throws SQLException;
        void addCategory(String name,Type type,Long parent) throws SQLException;
        void renameCategory(long id,String name) throws SQLException;
        void deleteCategoryEntries(long id) throws SQLException;
        void moveEntries(long source,long target) throws SQLException;
        void deleteCategory(long id) throws SQLException;
        void saveEntry(Entry entry,long amount,boolean insert) throws SQLException;
        void deleteEntry(long id) throws SQLException;
    }
}
