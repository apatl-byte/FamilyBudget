package com.familybudget.controller;

import com.familybudget.model.Budget.*;
import com.familybudget.ui.Icons;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.List;
import static com.familybudget.controller.Forms.*;

final class DirectoryController {
    private final MainController app;
    DirectoryController(MainController app) { this.app=app; }

    Node members() {
        var list=new ListView<Member>(); list.getItems().setAll(app.data.members());
        list.setPlaceholder(label("Участников пока нет","muted"));
        list.getStyleClass().add("directory-list");
        list.setCellFactory(view -> new ListCell<>() {
            @Override protected void updateItem(Member member,boolean empty) {
                super.updateItem(member,empty);
                setText(null);
                setGraphic(empty || member==null ? null : directoryRow(
                    iconTile(Icons.PEOPLE,"neutral-icon"),label(member.name(),"entry-name")));
            }
        });
        var pane=page("Участники семьи",list,row(emphasized("Добавить",() -> member(null)),
            button("Переименовать",() -> member(selected(list.getSelectionModel().getSelectedItem()))),
            destructive("Удалить",() -> {
                var m=selected(list.getSelectionModel().getSelectedItem());
                if(confirm("Удалить участника «"+m.name()+"»? Его операции останутся в истории.")) {
                    app.service.removeMember(m.id()); app.refresh(5);
                }
            })));
        VBox.setVgrow(list,Priority.ALWAYS); return pane;
    }
    private static HBox directoryRow(Node... nodes) {
        var row=new HBox(11,nodes);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }
    private void member(Member old) {
        var name=new TextField(old==null ? "" : old.name()); var initial=new TextField("0");
        var form=grid(); field(form,0,"Имя",name);
        if(old==null && app.data.settings().mode()==Mode.SEPARATE) field(form,1,"Начальный остаток",initial);
        dialog(old==null ? "Добавить участника" : "Изменить имя",form,() -> {
            app.service.member(old==null ? null : old.id(),name.getText(),amount(initial.getText())); app.refresh(5);
        });
    }
    Node categories() {
        var snapshot=app.data;
        var list=new ListView<Category>(); list.getItems().setAll(app.data.categories());
        list.setPlaceholder(label("Категорий пока нет","muted"));
        list.getStyleClass().add("directory-list");
        list.setCellFactory(view -> new ListCell<>() {
            @Override protected void updateItem(Category c,boolean empty) {
                super.updateItem(c,empty);
                setText(null);
                if (empty || c==null) {
                    setGraphic(null);
                    return;
                }
                boolean income=c.type()==Type.INCOME;
                var kind=label(c.type().toString(),income ? "income-tag" : "expense-tag");
                var name=label(snapshot.categoryPath(c.id()),"entry-name");
                var gap=new Region();
                HBox.setHgrow(gap,Priority.ALWAYS);
                var row=directoryRow(iconTile(income ? Icons.INCOME : Icons.EXPENSE,
                    income ? "income-icon" : "expense-icon"),name,gap,kind);
                setGraphic(row);
            }
        });
        var pane=page("Категории",list,row(emphasized("Добавить",() -> category(null)),
            button("Переименовать",() -> category(selected(list.getSelectionModel().getSelectedItem()))),
            button("Объединить",() -> remove(selected(list.getSelectionModel().getSelectedItem()),true)),
            destructive("Удалить",() -> remove(selected(list.getSelectionModel().getSelectedItem()),false))));
        VBox.setVgrow(list,Priority.ALWAYS); return pane;
    }
    private void category(Category old) {
        var name=new TextField(old==null ? "" : old.name());
        var type=combo(List.of(Type.INCOME,Type.EXPENSE)); type.setValue(old==null ? Type.EXPENSE : old.type());
        var parent=new ComboBox<Category>(); parent.setPromptText("Верхний уровень");
        Runnable roots=() -> parent.getItems().setAll(app.data.categories().stream()
            .filter(c -> c.parent()==null && c.type()==type.getValue()).toList());
        roots.run(); type.setOnAction(e -> { parent.setValue(null); roots.run(); });
        if(old!=null && old.parent()!=null) parent.setValue(app.data.category(old.parent()));
        type.setDisable(old!=null); parent.setDisable(old!=null);
        var form=grid(); field(form,0,"Название",name); field(form,1,"Тип",type); field(form,2,"Родитель",parent);
        dialog(old==null ? "Добавить категорию" : "Изменить название",form,() -> {
            app.service.category(old==null ? null : old.id(),name.getText(),type.getValue(),
                parent.getValue()==null ? null : parent.getValue().id()); app.refresh(4);
        });
    }
    private void remove(Category old,boolean merge) {
        var dest=combo(app.data.categories().stream().filter(c -> c.id()!=old.id() && c.type()==old.type()).toList());
        display(dest,c -> app.data.categoryPath(c.id()));
        dest.setPromptText(merge ? "Выберите категорию" : "Удалить операции");
        var form=page(old.name(),new Label("Перенести собственные операции в категорию"),dest,
            new Label("Подкатегории станут самостоятельными."));
        confirmableDialog(merge ? "Объединение категорий" : "Удаление категории",form,() -> {
            Category target=dest.getValue();
            if(merge) selected(target);
            String action=target==null ? "Удалить категорию вместе с её собственными операциями?" :
                "Перенести операции в «"+target.name()+"» и удалить исходную категорию?";
            if (!confirm(action)) return false;
            app.service.removeCategory(old.id(),target==null ? null : target.id());
            app.refresh(4);
            return true;
        });
    }
}
