package com.familybudget.controller;

import com.familybudget.ui.Icons;
import com.familybudget.ui.ThemeManager;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.util.StringConverter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Collection;
import java.util.function.Function;

final class Forms {
    private Forms() {}
    @FunctionalInterface interface Action { void run() throws Exception; }
    static void attempt(Action action) {
        try { action.run(); }
        catch(Exception e) {
            if(!(e instanceof IllegalArgumentException))
                System.getLogger("FamilyBudget").log(System.Logger.Level.WARNING,"Операция не выполнена",e);
            var alert=new Alert(Alert.AlertType.ERROR,e.getMessage()==null ? "Не удалось выполнить операцию." : e.getMessage());
            alert.setTitle("Ошибка");
            alert.setHeaderText("Проверьте данные");
            alert.setGraphic(iconTile(Icons.ALERT,"expense-icon"));
            ThemeManager.show(alert);
        }
    }
    static Button button(String text,Action action) {
        Button b=new Button(text);
        b.setOnAction(event -> attempt(action));
        return b;
    }
    static boolean confirm(String question) {
        ButtonType yes=new ButtonType("Да",ButtonBar.ButtonData.YES);
        ButtonType no=new ButtonType("Нет",ButtonBar.ButtonData.NO);
        var alert=new Alert(Alert.AlertType.CONFIRMATION,question,yes,no);
        alert.setTitle("Подтверждение");
        alert.setHeaderText("Подтвердите действие");
        alert.setGraphic(iconTile(Icons.CONFIRM,"neutral-icon"));
        alert.getDialogPane().lookupButton(yes).getStyleClass().add("danger");
        ((Button)alert.getDialogPane().lookupButton(yes)).setDefaultButton(false);
        ((Button)alert.getDialogPane().lookupButton(no)).setDefaultButton(true);
        ((Button)alert.getDialogPane().lookupButton(no)).setCancelButton(true);
        return ThemeManager.show(alert).orElse(no)==yes;
    }
    static VBox page(String title,Node... children) {
        Label heading=new Label(title);
        heading.getStyleClass().add("title");
        VBox box=new VBox(18,heading);
        box.getStyleClass().add("page");
        box.getChildren().addAll(children);
        return box;
    }
    static StackPane iconTile(Icons icon,String style) {
        var tile=new StackPane(icon.graphic());
        tile.getStyleClass().addAll("icon-tile",style);
        return tile;
    }
    static VBox card(Node... children) {
        VBox box=new VBox(12,children);
        box.getStyleClass().add("card");
        return box;
    }
    static Label label(String text,String style) {
        Label label=new Label(text);
        label.getStyleClass().add(style);
        return label;
    }
    static ScrollPane scroll(Node content) {
        ScrollPane pane=new ScrollPane(content);
        pane.setFitToWidth(true);
        pane.getStyleClass().add("page-scroll");
        return pane;
    }
    static Button emphasized(String text,Action action) {
        Button b=button(text,action);
        b.getStyleClass().add("primary");
        return b;
    }
    static Button destructive(String text,Action action) {
        Button b=button(text,action);
        b.getStyleClass().add("danger");
        return b;
    }
    static FlowPane row(Node... nodes) {
        FlowPane flow=new FlowPane(10,8,nodes);
        flow.setAlignment(Pos.CENTER_LEFT);
        return flow;
    }
    static GridPane grid() { GridPane g=new GridPane(); g.setVgap(12); g.setHgap(20); return g; }
    static void field(GridPane g,int i,String name,Node control) {
        Label label=new Label(name);
        label.setLabelFor(control);
        g.addRow(i,label,control);
        if (control instanceof Region region) {
            region.setMaxWidth(Double.MAX_VALUE);
            GridPane.setHgrow(control,Priority.ALWAYS);
        }
    }
    static <T> ComboBox<T> combo(Collection<T> values) {
        ComboBox<T> c=new ComboBox<>(); c.getItems().setAll(values); c.setMaxWidth(320); return c;
    }
    static <T> void display(ComboBox<T> box,Function<T,String> label) {
        box.setConverter(new StringConverter<>() {
            public String toString(T value) { return value==null ? "" : label.apply(value); }
            public T fromString(String value) { throw new UnsupportedOperationException(); }
        });
    }
    static <T> T selected(T value) {
        if(value==null) throw new IllegalArgumentException("Сначала выберите запись.");
        return value;
    }
    static BigDecimal amount(String input) {
        try { return new BigDecimal(input.strip().replace(',','.')); }
        catch(NumberFormatException e) { throw new IllegalArgumentException("Введите сумму цифрами, например 1250,50.",e); }
    }
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd.MM.uuuu")
        .withResolverStyle(ResolverStyle.STRICT);

    static DatePicker datePicker(LocalDate value) {
        DatePicker picker=new DatePicker(value);
        picker.setPromptText("ДД.ММ.ГГГГ");
        picker.setConverter(new StringConverter<>() {
            public String toString(LocalDate day) { return day==null ? "" : DATE.format(day); }
            public LocalDate fromString(String text) {
                try { return parseDate(text); }
                catch (IllegalArgumentException ex) { return picker.getValue(); }
            }
        });
        setDate(picker,value);
        return picker;
    }
    static void setDate(DatePicker picker,LocalDate value) {
        picker.setValue(value);
        picker.getEditor().setText(picker.getConverter().toString(value));
    }
    static LocalDate date(DatePicker picker) { return parseDate(picker.getEditor().getText()); }
    private static LocalDate parseDate(String text) {
        if (text==null || text.isBlank()) return null;
        try {
            String trimmed=text.strip();
            return trimmed.indexOf('.')>=0 ? LocalDate.parse(trimmed,DATE) : LocalDate.parse(trimmed);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Введите действительную дату в формате ДД.ММ.ГГГГ.",e);
        }
    }
    @FunctionalInterface interface ConfirmedAction { boolean run() throws Exception; }
    static void dialog(String title,Node content,Action save) {
        confirmableDialog(title,content,() -> { save.run(); return true; });
    }
    static void confirmableDialog(String title,Node content,ConfirmedAction save) {
        Dialog<Void> dialog=new Dialog<>();
        dialog.setTitle(title);
        dialog.setHeaderText(title);
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().setMinWidth(440);
        ButtonType ok=new ButtonType("Сохранить",ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(ok,new ButtonType("Отмена",ButtonBar.ButtonData.CANCEL_CLOSE));
        dialog.getDialogPane().lookupButton(ok).getStyleClass().add("primary");
        dialog.getDialogPane().lookupButton(ok).addEventFilter(javafx.event.ActionEvent.ACTION,e -> {
            e.consume();
            attempt(() -> { if (save.run()) dialog.close(); });
        });
        ThemeManager.show(dialog);
    }
}
