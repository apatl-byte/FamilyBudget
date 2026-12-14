package com.familybudget.service;

import com.familybudget.model.Budget;
import com.familybudget.model.Budget.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static java.math.BigDecimal.ZERO;

public final class Reports {
    private Reports() {}
    public record Balances(BigDecimal family,Map<Long,BigDecimal> personal) {}
    public record Totals(BigDecimal income,BigDecimal expense,Map<Long,BigDecimal> byCategory) {
        public BigDecimal difference() { return income.subtract(expense); }
    }
    public static Balances balances(Budget b) {
        boolean separate=b.settings().mode()==Mode.SEPARATE;
        BigDecimal family=b.settings().opening();
        Map<Long,BigDecimal> personal=new LinkedHashMap<>();
        if(separate) for(Member m:b.members()) personal.put(m.id(),m.opening());
        for(Entry e:b.entries()) {
            BigDecimal delta=e.type()==Type.EXPENSE ? e.amount().negate() : e.amount();
            if(e.type()==Type.TRANSFER) {
                if(separate) {
                    adjust(personal,e.sender(),delta.negate());
                    adjust(personal,e.receiver(),delta);
                }
            } else if(separate) adjust(personal,e.member(),delta);
            else family=family.add(delta);
        }
        if(separate) family=personal.values().stream().reduce(ZERO,BigDecimal::add);
        return new Balances(family,personal);
    }
    private static void adjust(Map<Long,BigDecimal> balances,Party party,BigDecimal delta) {
        balances.computeIfPresent(party.id(),(id,amount) -> amount.add(delta));
    }
    public static List<Entry> filter(Budget b,LocalDate from,LocalDate until,Type type,Party person,Long category) {
        BudgetService.require(from==null || until==null || !from.isAfter(until),"Начало периода позже окончания.");
        return b.entries().stream().filter(e -> (from==null || !e.date().isBefore(from))
            && (until==null || !e.date().isAfter(until)) && (type==null || type==e.type())
            && (person==null || matches(person,e.member()) || matches(person,e.sender()) || matches(person,e.receiver()))
            && (category==null || Objects.equals(category,e.category()))).toList();
    }
    private static boolean matches(Party filter,Party p) {
        if(p==null) return false;
        return filter.id()==null ? filter.equals(p) : filter.id().equals(p.id());
    }
    public static Totals totals(Budget b,List<Entry> entries,Long detail) {
        BigDecimal income=ZERO,expense=ZERO;
        Map<Long,BigDecimal> values=new LinkedHashMap<>();
        for(Entry e:entries) {
            if(e.type()==Type.INCOME) income=income.add(e.amount());
            if(e.type()!=Type.EXPENSE) continue;
            expense=expense.add(e.amount());
            Category c=b.category(e.category());
            long root=c.parent()==null ? c.id() : c.parent();
            if(detail==null || detail==root) values.merge(detail==null ? root : c.id(),e.amount(),BigDecimal::add);
        }
        return new Totals(income,expense,values);
    }
}
