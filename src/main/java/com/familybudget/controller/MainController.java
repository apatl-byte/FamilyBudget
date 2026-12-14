package com.familybudget.controller;

import com.familybudget.model.Budget;
import com.familybudget.model.Budget.*;
import com.familybudget.repository.Database;
import com.familybudget.service.*;
import com.familybudget.ui.Icons;
import com.familybudget.ui.ThemeManager;
import javafx.beans.binding.Bindings;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import java.io.File;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.*;
import static com.familybudget.controller.Forms.*;

public final class MainController {
    private final BorderPane root;
    final BudgetService service;
    final EntryService entries;
    final BudgetFiles files;
    Budget data;
    private final TabPane tabs;
    private final VBox navigation;
    private final ThemeManager themes;
    private final FilePrompts filePrompts;

    @FunctionalInterface
    public interface FilePrompts {
        File choose(String title,String pattern,boolean save);
    }
    private final DecimalFormat amounts=new DecimalFormat("#,##0.00",DecimalFormatSymbols.getInstance(Locale.forLanguageTag("ru")));
    private static final DateTimeFormatter MONTH=DateTimeFormatter.ofPattern("LLLL yyyy",Locale.forLanguageTag("ru"));

    public MainController(BorderPane root,Database db,ThemeManager themes) {
        this(root,db,themes,(title,pattern,save) -> choose(root,title,pattern,save));
    }

    public MainController(BorderPane root,Database db,ThemeManager themes,FilePrompts filePrompts) {
        this.root=root;
        this.themes=themes;
        this.filePrompts=filePrompts;
        this.tabs=(TabPane)root.getCenter();
        tabs.getStyleClass().add("workspace-tabs");
        navigation=buildNavigation();
        service=new BudgetService(db); entries=new EntryService(db); files=new BudgetFiles(db);
    }
    private VBox buildNavigation() {
        var brand=new HBox(10,label("FamilyBudget","wordmark"));
        brand.getChildren().addFirst(iconTile(Icons.WALLET,"brand-icon"));
        brand.setAlignment(Pos.CENTER_LEFT);
        var links=new VBox(5);
        var group=new ToggleGroup();
        var icons=List.of(Icons.HOME,Icons.ADD,Icons.HISTORY,Icons.CHART,Icons.CATEGORIES,Icons.PEOPLE,Icons.SETTINGS);
        for (int i=0;i<tabs.getTabs().size();i++) {
            Tab tab=tabs.getTabs().get(i);
            var choice=new ToggleButton(tab.getText(),icons.get(i).graphic());
            choice.getStyleClass().add("nav-button");
            choice.setMaxWidth(Double.MAX_VALUE);
            choice.setAccessibleRole(AccessibleRole.TOGGLE_BUTTON);
            choice.setToggleGroup(group);
            choice.setOnAction(event -> { tabs.getSelectionModel().select(tab); choice.setSelected(true); });
            choice.setSelected(tabs.getSelectionModel().getSelectedItem()==tab);
            tabs.getSelectionModel().selectedItemProperty().addListener((value,previous,next) -> {
                if(next==tab) choice.setSelected(true);
            });
            links.getChildren().add(choice);
        }
        var result=new VBox(32,brand,links);
        result.getStyleClass().add("navigation");
        return result;
    }

    public void open() throws SQLException { refresh(0); }
    void refresh(int tab) throws SQLException {
        data=service.read();
        if(data.settings()==null) {
            showSetup();
            return;
        }
        var editor=new LedgerController(this);
        var directory=new DirectoryController(this);
        List<Node> pages=List.of(dashboard(),editor.entry(null),editor.history(),new StatisticsController(this).view(),
            directory.categories(),directory.members(),settings());
        for(int i=0;i<pages.size();i++) tabs.getTabs().get(i).setContent(pages.get(i));
        tabs.getSelectionModel().select(tab);
        root.setLeft(navigation);
        root.setCenter(tabs);
    }
    String money(BigDecimal value) { return amounts.format(value)+" "+data.settings().currency(); }

    static VBox metric(String heading,String value,Icons icon,String tone) {
        var top=new HBox(9,iconTile(icon,tone),label(heading,"muted"));
        top.setAlignment(Pos.CENTER_LEFT);
        var amount=label(value,"metric-value");
        amount.setTooltip(new Tooltip(value));
        amount.setMinWidth(0);
        amount.setMaxWidth(Double.MAX_VALUE);
        var metric=card(top,amount);
        metric.setMinWidth(0);
        metric.getStyleClass().add("metric");
        return metric;
    }

    static GridPane metrics(VBox... cards) {
        var grid=new GridPane();
        grid.setHgap(12);
        for (int i=0;i<cards.length;i++) {
            var width=new ColumnConstraints();
            width.setPercentWidth(100.0/cards.length);
            grid.getColumnConstraints().add(width);
            grid.add(cards[i],i,0);
        }
        return grid;
    }
    private void showSetup() {
        tabs.getTabs().forEach(item -> item.setContent(null));
        root.setLeft(null);
        root.setCenter(setup());
    }
    private Node setup() {
        var mode=combo(List.of(Mode.values())); mode.setValue(Mode.COMMON);
        var code=combo(BudgetService.CURRENCIES); code.setValue("RUB");
        var common=new TextField("0");
        var form=grid(); field(form,0,"Режим бюджета",mode); field(form,1,"Валюта",code);
        field(form,2,"Общий начальный остаток",common);
        var rows=new VBox(6);
        List<TextField> names=new ArrayList<>(), amounts=new ArrayList<>();
        Runnable add=() -> {
            var name=new TextField(); name.setPromptText("Имя участника");
            var initial=new TextField("0"); initial.setPromptText("Личный начальный остаток");
            initial.disableProperty().bind(mode.valueProperty().isNotEqualTo(Mode.SEPARATE));
            var line=new HBox(8,name,initial);
            line.getChildren().add(button("Убрать",() -> {
                rows.getChildren().remove(line); names.remove(name); amounts.remove(initial);
            }));
            rows.getChildren().add(line); names.add(name); amounts.add(initial);
        };
        add.run();
        common.disableProperty().bind(mode.valueProperty().isNotEqualTo(Mode.COMMON));
        Button start=button("Создать бюджет",() -> {
            var members=new ArrayList<Opening>();
            for(int i=0;i<names.size();i++) members.add(new Opening(names.get(i).getText(),
                mode.getValue()==Mode.SEPARATE ? amount(amounts.get(i).getText()) : BigDecimal.ZERO));
            service.setup(mode.getValue(),code.getValue(),mode.getValue()==Mode.COMMON ? amount(common.getText()) : BigDecimal.ZERO,members);
            refresh(0);
        });
        start.getStyleClass().add("primary");
        var settings=card(label("Параметры бюджета","section-title"),form);
        var members=card(label("Участники и личные начальные остатки","section-title"),rows,
            button("Добавить участника",add::run));
        var pane=page("Первоначальная настройка",settings,members,
            row(start,button("Восстановить из копии",this::restore)),themeRow());
        pane.getChildren().addFirst(label("FamilyBudget","wordmark"));
        pane.getStyleClass().add("setup-page");
        var frame=new StackPane(pane);
        frame.setAlignment(Pos.TOP_CENTER);
        return scroll(frame);
    }
    private Node dashboard() {
        var balances=Reports.balances(data);
        var today=LocalDate.now();
        var totals=Reports.totals(data,Reports.filter(data,today.withDayOfMonth(1),today,null,null,null),null);
        Label amount=label(money(balances.family()),"balance");
        amount.setWrapText(true);
        var chip=label(data.settings().mode()==Mode.COMMON ? "Общий бюджет" : "Раздельный бюджет","hero-chip");
        var heading=new HBox(12,label("Семейный баланс","hero-caption"),new Region(),chip);
        heading.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(heading.getChildren().get(1),Priority.ALWAYS);
        var balanceCard=new VBox(14,heading,amount);
        balanceCard.getStyleClass().add("balance-card");

        var title=new HBox(label("Главная","title"),new Region(),label(MONTH.format(today),"month-label"));
        title.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(title.getChildren().get(1),Priority.ALWAYS);
        var pane=page("Главная",balanceCard,label("С начала месяца","section-title"),
            metrics(metric("Доходы",money(totals.income()),Icons.INCOME,"income-icon"),
                metric("Расходы",money(totals.expense()),Icons.EXPENSE,"expense-icon"),
                metric("Разница",money(totals.difference()),Icons.CHART,"neutral-icon")));
        pane.getChildren().set(0,title);

        if(data.settings().mode()==Mode.SEPARATE) {
            var list=new ListView<String>();
            data.members().forEach(m -> list.getItems().add(m.name()+"   "+money(balances.personal().get(m.id()))));
            list.setPlaceholder(label("Добавьте участника, чтобы вести раздельный бюджет","muted"));
            list.setPrefHeight(Math.max(66,Math.min(190,44*data.members().size()+4)));
            pane.getChildren().add(card(label("Остатки участников","section-title"),list));
        }
        pane.getChildren().add(recentEntries());
        return scroll(pane);
    }

    private VBox recentEntries() {
        var heading=new HBox(label("Последние операции","section-title"),new Region(),
            button("Вся история",() -> tabs.getSelectionModel().select(2)));
        heading.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(heading.getChildren().get(1),Priority.ALWAYS);
        var list=new VBox();
        if (data.entries().isEmpty()) {
            list.getChildren().add(new VBox(10,label("Операций пока нет","muted"),
                emphasized("Добавить операцию",() -> tabs.getSelectionModel().select(1))));
        }
        for (Entry entry:data.entries().stream().limit(4).toList()) {
            var title=entry.type()==Type.TRANSFER ? "Перевод" : data.categoryPath(entry.category());
            var detail=entry.date().format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))+"  ·  "+
                (entry.type()==Type.TRANSFER ? entry.sender()+" → "+entry.receiver() : entry.member());
            var glyph=switch(entry.type()) {
                case INCOME -> iconTile(Icons.INCOME,"income-icon");
                case EXPENSE -> iconTile(Icons.EXPENSE,"expense-icon");
                case TRANSFER -> iconTile(Icons.TRANSFER,"neutral-icon");
            };
            var details=new VBox(4,label(title,"entry-name"),label(detail,"muted"));
            details.setMinWidth(0);
            HBox.setHgrow(details,Priority.ALWAYS);
            var sign=entry.type()==Type.INCOME ? "+" : entry.type()==Type.EXPENSE ? "−" : "";
            var amount=label(sign+money(entry.amount()),"entry-amount");
            if(entry.type()==Type.INCOME) amount.getStyleClass().add("positive");
            amount.setMinWidth(Region.USE_PREF_SIZE);
            var entryRow=new HBox(12,glyph,details,amount);
            entryRow.setAlignment(Pos.CENTER_LEFT);
            entryRow.getStyleClass().add("recent-row");
            list.getChildren().add(entryRow);
        }
        return card(heading,list);
    }

    private FlowPane themeRow() {
        var choice=combo(List.of(ThemeManager.Mode.values()));
        choice.setId("theme-mode");
        choice.setValue(themes.mode());
        var name=new Label("Тема интерфейса");
        name.setLabelFor(choice);
        choice.setOnAction(event -> attempt(() -> {
            if (choice.getValue()==null || choice.getValue()==themes.mode()) return;
            try { themes.select(choice.getValue()); }
            finally { choice.setValue(themes.mode()); }
        }));
        Label status=label("","muted");
        status.textProperty().bind(Bindings.createStringBinding(() -> {
            if (themes.mode()!=ThemeManager.Mode.SYSTEM) return "";
            return themes.paletteProperty().get()==javafx.application.ColorScheme.DARK ? "Сейчас тёмная" : "Сейчас светлая";
        },themes.modeProperty(),themes.paletteProperty()));
        return row(name,choice,status);
    }

    private static File choose(BorderPane root,String title,String pattern,boolean save) {
        FileChooser chooser=new FileChooser(); chooser.setTitle(title);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(title,pattern));
        if(save) chooser.setInitialFileName("FamilyBudget-"+LocalDate.now()+pattern.substring(1));
        return save ? chooser.showSaveDialog(root.getScene().getWindow()) : chooser.showOpenDialog(root.getScene().getWindow());
    }
    private void restore() throws Exception {
        File file=filePrompts.choose("Резервная копия","*.db",false);
        if(file!=null && confirm("Заменить текущий бюджет данными из выбранной копии?")) {
            files.restore(file.toPath()); refresh(0);
        }
    }
    private static ButtonType resetPrompt(String heading,String message,ButtonType... actions) {
        var cancel=new ButtonType("Отмена",ButtonBar.ButtonData.CANCEL_CLOSE);
        var alert=new Alert(Alert.AlertType.WARNING);
        alert.setTitle("Сброс бюджета");
        alert.setHeaderText(heading);
        alert.setGraphic(iconTile(Icons.ALERT,"expense-icon"));
        var pane=alert.getDialogPane();
        pane.setPrefWidth(490);
        var text=new Label(message);
        text.setWrapText(true);
        text.setMinHeight(Region.USE_PREF_SIZE);
        pane.setContent(text);
        pane.getButtonTypes().setAll(cancel);
        pane.getButtonTypes().addAll(actions);
        for(ButtonType action:actions) {
            var button=(Button)pane.lookupButton(action);
            button.setDefaultButton(false);
            if(action.getButtonData()==ButtonBar.ButtonData.YES) button.getStyleClass().add("danger");
        }
        var stop=(Button)pane.lookupButton(cancel);
        stop.setDefaultButton(true);
        stop.setCancelButton(true);
        alert.setOnShown(event -> stop.requestFocus());
        return ThemeManager.show(alert).orElse(cancel);
    }

    private void resetBudget() throws Exception {
        var save=new ButtonType("Создать копию",ButtonBar.ButtonData.OTHER);
        var skip=new ButtonType("Без копии",ButtonBar.ButtonData.OTHER);
        var choice=resetPrompt("Создать резервную копию?",
            "При сбросе будут удалены все операции, участники, категории и настройки бюджета. "
            +"Тема оформления сохранится. Для восстановления бюджета понадобится резервная копия.",save,skip);
        File backup=null;
        if(choice==save) {
            backup=filePrompts.choose("Резервная копия","*.db",true);
            if(backup==null) return;
            files.backup(backup.toPath());
        } else if(choice!=skip) return;

        var erase=new ButtonType("Сбросить бюджет",ButtonBar.ButtonData.YES);
        var status=backup==null ? "Новая резервная копия не создана." : "Резервная копия сохранена.";
        if(resetPrompt("Удалить все данные бюджета?",status
            +" После удаления откроется первоначальная настройка. Отменить удаление нельзя.",erase)!=erase) return;
        data=files.reset(data,backup==null ? null : backup.toPath());
        showSetup();
    }

    private Node settings() {
        var code=combo(BudgetService.CURRENCIES); code.setValue(data.settings().currency());
        var save=button("Сохранить валюту",() -> { service.setCurrency(code.getValue()); refresh(6); });
        code.setDisable(data.settings().currencyLocked()); save.setDisable(code.isDisabled());
        var from=datePicker(null); var until=datePicker(null);
        var exportStatus=label("","status-line");
        exportStatus.setWrapText(true);
        var backupStatus=label("","status-line");
        backupStatus.setWrapText(true);
        var currency=card(label("Валюта бюджета","section-title"),row(new Label("Валюта"),code,save),
            label(data.settings().currencyLocked() ? "Валюта зафиксирована после первой операции." :
                "Валюту можно изменить до первой операции.","muted"));
        var appearance=card(label("Оформление","section-title"),themeRow());
        var export=card(label("Экспорт истории","section-title"),
            label("Оставьте даты пустыми, чтобы выгрузить всю историю.","muted"),
            row(new Label("С"),from,new Label("По"),until),row(emphasized("Экспортировать CSV",() -> {
                var a=date(from); var z=date(until); var file=filePrompts.choose("История операций","*.csv",true);
                if(file!=null) { files.export(file.toPath(),service.read(),a,z); exportStatus.setText("CSV сохранён: "+file.getName()); }
            }),exportStatus));
        var backup=card(label("Резервные копии","section-title"),
            row(button("Создать резервную копию",() -> {
                var file=filePrompts.choose("Резервная копия","*.db",true);
                if(file!=null) { files.backup(file.toPath()); backupStatus.setText("Копия сохранена: "+file.getName()); }
            }),button("Восстановить из копии",this::restore),backupStatus));
        var warning=label("Все данные бюджета будут удалены. Тема оформления сохранится.","muted");
        warning.setWrapText(true);
        var reset=card(label("Сброс бюджета","section-title"),warning,
            destructive("Сбросить бюджет",this::resetBudget));
        return scroll(page("Настройки",currency,appearance,export,backup,reset));
    }
}
