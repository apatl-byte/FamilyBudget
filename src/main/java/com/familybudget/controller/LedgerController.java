package com.familybudget.controller;

import com.familybudget.model.Budget.*;
import com.familybudget.service.Reports;
import javafx.beans.property.ReadOnlyStringWrapper;
import com.familybudget.ui.Icons;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import static com.familybudget.controller.Forms.*;

final class LedgerController {
    private final MainController app;
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd.MM.yyyy");
    LedgerController(MainController app) { this.app=app; }

    private ComboBox<Party> parties(Party old) {
        var choices=new ArrayList<Party>();
        app.data.members().forEach(m -> choices.add(new Party(m.id(),m.name())));
        if(old!=null) {
            choices.removeIf(p -> Objects.equals(old.id(),p.id()));
            choices.add(0,old);
        }
        var result=combo(choices); result.setValue(old); return result;
    }
    Node entry(Entry old) {
        var type=combo(List.of(Type.values())); type.setValue(old==null ? Type.EXPENSE : old.type());
        type.setDisable(old!=null);
        var sum=new TextField(old==null ? "" : old.amount().toPlainString());
        sum.setPromptText("0,00");
        var day=datePicker(old==null ? LocalDate.now() : old.date());
        var member=parties(old==null ? null : old.member());
        var sender=parties(old==null ? null : old.sender());
        var receiver=parties(old==null ? null : old.receiver());
        ComboBox<Category> category=new ComboBox<>();
        display(category,c -> app.data.categoryPath(c.id()));
        var comment=new TextField(old==null ? "" : old.comment());
        comment.setPromptText("Необязательно");
        var fields=grid();
        field(fields,0,"Тип операции",type); field(fields,1,"Дата",day); field(fields,2,"Сумма",sum);
        field(fields,3,"Категория",category); field(fields,4,"Участник",member);
        field(fields,5,"Отправитель",sender); field(fields,6,"Получатель",receiver); field(fields,7,"Комментарий",comment);
        Runnable adapt=() -> {
            boolean transfer=type.getValue()==Type.TRANSFER;
            category.getItems().setAll(app.data.categories().stream().filter(c -> c.type()==type.getValue()).toList());
            category.setValue(null); category.setDisable(transfer); member.setDisable(transfer);
            sender.setDisable(!transfer); receiver.setDisable(!transfer);
            for (int i=3;i<8;i++) {
                int row=transfer ? Math.max(3,i-2) : Math.min(i,5);
                GridPane.setRowIndex(fields.getChildren().get(i*2),row);
                GridPane.setRowIndex(fields.getChildren().get(i*2+1),row);
            }
        };
        adapt.run(); type.valueProperty().addListener((value,previous,next) -> adapt.run());
        for (int i=3;i<=6;i++) {
            Node label=fields.getChildren().get(i*2);
            Node control=fields.getChildren().get(i*2+1);
            label.visibleProperty().bind(control.disableProperty().not());
            label.managedProperty().bind(label.visibleProperty());
            control.visibleProperty().bind(control.disableProperty().not());
            control.managedProperty().bind(control.visibleProperty());
        }
        if(old!=null && old.category()!=null) category.setValue(app.data.category(old.category()));
        Action save=() -> {
            Long id=category.getValue()==null ? null : category.getValue().id();
            app.entries.save(old,new Entry(0,type.getValue(),amount(sum.getText()),date(day),id,member.getValue(),
                sender.getValue(),receiver.getValue(),comment.getText()));
            app.refresh(2);
        };
        if(old!=null) { dialog("Изменить операцию",fields,save); return fields; }
        var button=emphasized("Записать операцию",save);
        button.setGraphic(Icons.ADD.graphic());
        var form=card(fields,row(button));
        form.setMaxWidth(620);
        return scroll(page("Новая операция",form));
    }
    private static void column(TableView<Entry> table,String label,int width,Function<Entry,String> text) {
        TableColumn<Entry,String> col=new TableColumn<>(label);
        col.setCellValueFactory(v -> new ReadOnlyStringWrapper(text.apply(v.getValue())));
        col.setPrefWidth(width);
        col.setMinWidth(width);
        if (label.equals("Сумма")) col.getStyleClass().add("amount-column");
        col.setSortable(false);
        col.setCellFactory(ignored -> new TableCell<>() {
            @Override protected void updateItem(String value,boolean empty) {
                super.updateItem(value,empty);
                setText(empty ? null : value);
                setTooltip(empty || value==null || value.isBlank() ? null : new Tooltip(value));
                setAlignment(label.equals("Сумма") ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
            }
        });
        table.getColumns().add(col);
    }
    Node history() {
        var table=new TableView<Entry>();
        table.setPlaceholder(label("За выбранный период операций нет","muted"));
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        var snapshot=app.data;
        column(table,"Дата",89,e -> e.date().format(DATE));
        column(table,"Тип",76,e -> e.type().toString());
        column(table,"Категория",133,e -> snapshot.categoryPath(e.category()));
        column(table,"Сумма",128,e -> app.money(e.amount()));
        column(table,"Участник",82,e -> Objects.toString(e.member(),""));
        column(table,"Отправитель",96,e -> Objects.toString(e.sender(),""));
        column(table,"Получатель",91,e -> Objects.toString(e.receiver(),""));
        column(table,"Комментарий",130,Entry::comment);
        var commentColumn=table.getColumns().getLast();
        double fixed=table.getColumns().stream().mapToDouble(TableColumn::getPrefWidth).sum()-commentColumn.getPrefWidth();
        table.widthProperty().addListener((value,previous,next) ->
            commentColumn.setPrefWidth(Math.max(commentColumn.getMinWidth(),next.doubleValue()-fixed-20)));
        var from=datePicker(null); var until=datePicker(null);
        var type=combo(List.of(Type.values())); type.setPromptText("Все типы");
        var people=new LinkedHashSet<Party>();
        app.data.members().forEach(m -> people.add(new Party(m.id(),m.name())));
        app.data.entries().forEach(e -> {
            for(Party p:new Party[]{e.member(),e.sender(),e.receiver()}) if(p!=null && p.id()==null) people.add(p);
        });
        var person=combo(people); person.setPromptText("Все участники");
        var cat=combo(app.data.categories()); display(cat,c -> app.data.categoryPath(c.id())+" · "+c.type()); cat.setPromptText("Все категории");
        Action filter=() -> table.getItems().setAll(Reports.filter(app.data,date(from),date(until),type.getValue(),
            person.getValue(),cat.getValue()==null ? null : cat.getValue().id()));
        table.getItems().setAll(app.data.entries());
        var filters=card(row(new Label("С"),from,new Label("По"),until),
            row(type,person,cat,emphasized("Применить",filter),button("Сбросить",() -> app.refresh(2))));
        var pane=page("История операций",filters,table,
            row(button("Изменить",() -> entry(selected(table.getSelectionModel().getSelectedItem()))),
            destructive("Удалить",() -> {
                var e=selected(table.getSelectionModel().getSelectedItem());
                if(confirm("Удалить выбранную операцию?")) { app.entries.delete(e); app.refresh(2); }
            })));
        VBox.setVgrow(table,Priority.ALWAYS); return pane;
    }
}
