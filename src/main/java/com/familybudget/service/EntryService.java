package com.familybudget.service;

import com.familybudget.model.Budget;
import com.familybudget.model.Budget.*;
import com.familybudget.repository.*;
import static com.familybudget.service.BudgetService.require;
import java.sql.*;
import java.time.LocalDate;
import java.util.Objects;

public final class EntryService {
    private final BudgetStore db;
    public EntryService(BudgetStore db) { this.db=db; }
    private static Party resolve(Budget b, Party chosen, Party previous) {
        require(chosen!=null,"Выберите участника.");
        if (previous!=null && Objects.equals(chosen.id(),previous.id())) return previous;
        return b.members().stream().filter(m -> Objects.equals(m.id(),chosen.id())).findFirst()
            .map(m -> new Party(m.id(),m.name())).orElseThrow(() -> new IllegalArgumentException("Выберите действующего участника."));
    }
    public void save(Entry previous,Entry input) throws SQLException {
        long amount=BudgetService.minor(input.amount());
        require(amount>0,"Сумма операции должна быть положительной.");
        require(input.date()!=null && !input.date().isAfter(LocalDate.now()),"Укажите дату не позднее сегодняшней.");
        Type type=input.type();
        require(type!=null,"Выберите тип операции.");
        db.withLedger(c -> {
            Budget b=c.read();
            require(b.settings()!=null,"Завершите настройку бюджета.");
            if (previous!=null) {
                require(b.entries().contains(previous),"Запись изменилась. Откройте её заново.");
                require(type==previous.type(),"Тип сохранённой операции зафиксирован.");
            }
            Party member=null,sender=null,receiver=null;
            if (type==Type.TRANSFER) {
                require(input.category()==null,"У перевода нет категории.");
                sender=resolve(b,input.sender(),previous==null ? null : previous.sender());
                receiver=resolve(b,input.receiver(),previous==null ? null : previous.receiver());
                require(sender.id()==null || !sender.id().equals(receiver.id()),"Отправитель и получатель должны различаться.");
            } else {
                require(input.category()!=null && b.category(input.category()).type()==type,"Выберите категорию нужного типа.");
                member=resolve(b,input.member(),previous==null ? null : previous.member());
            }
            String comment=Objects.toString(input.comment(),"");
            Entry record=new Entry(previous==null ? 0 : previous.id(),type,input.amount(),input.date(),input.category(),
                member,sender,receiver,comment);
            c.saveEntry(record,amount,previous==null);
            return null;
        });
    }
    public void delete(Entry old) throws SQLException {
        db.withLedger(c -> {
            require(c.read().entries().contains(old),"Запись изменилась. Откройте историю заново.");
            c.deleteEntry(old.id());
            return null;
        });
    }
}
