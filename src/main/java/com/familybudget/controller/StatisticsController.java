package com.familybudget.controller;

import com.familybudget.model.Budget.*;
import com.familybudget.service.Reports;
import com.familybudget.ui.Icons;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.chart.PieChart;
import javafx.scene.control.Label;
import javafx.scene.layout.*;
import java.time.LocalDate;
import static com.familybudget.controller.Forms.*;

final class StatisticsController {
    private final MainController app;
    StatisticsController(MainController app) { this.app=app; }

    Node view() {
        LocalDate today=LocalDate.now();
        var from=datePicker(today.withDayOfMonth(1));
        var until=datePicker(today);
        var person=combo(app.data.members());
        person.setPromptText("Вся семья");
        var detail=combo(app.data.categories().stream().filter(c -> c.parent()==null && c.type()==Type.EXPENSE).toList());
        detail.setPromptText("Все категории");

        var totals=new StackPane();
        var chart=new PieChart();
        chart.setAnimated(false);
        chart.setLegendVisible(false);
        chart.setLabelsVisible(false);
        chart.setMinSize(220,240);
        chart.setPrefSize(310,290);
        var pieTotal=label("","ring-number");
        var chartCenter=new VBox(3,label("Расходы","muted"),pieTotal);
        chartCenter.setAlignment(Pos.CENTER);
        chartCenter.getStyleClass().add("chart-center");
        chartCenter.setMaxSize(130,130);
        chartCenter.setMouseTransparent(true);
        var empty=label("За этот период расходов нет","muted");
        empty.setWrapText(true);
        var figure=new StackPane(chart,chartCenter,empty);
        figure.setMinWidth(0);
        HBox.setHgrow(figure,Priority.ALWAYS);

        var legend=new VBox(4);
        var legendScroll=scroll(legend);
        legendScroll.setPrefWidth(286);
        legendScroll.setMaxWidth(320);
        legendScroll.setMinWidth(200);
        legendScroll.setPrefViewportHeight(235);
        var figures=new HBox(18,figure,legendScroll);

        Action update=() -> {
            var member=person.getValue();
            var entries=Reports.filter(app.data,date(from),date(until),null,member==null ? null : new Party(member.id(),member.name()),null);
            var report=Reports.totals(app.data,entries,detail.getValue()==null ? null : detail.getValue().id());
            totals.getChildren().setAll(MainController.metrics(
                MainController.metric("Доходы",app.money(report.income()),Icons.INCOME,"income-icon"),
                MainController.metric("Расходы",app.money(report.expense()),Icons.EXPENSE,"expense-icon"),
                MainController.metric("Разница",app.money(report.difference()),Icons.CHART,"neutral-icon")));
            legend.getChildren().clear();
            chart.getData().clear();
            var ordered=report.byCategory().entrySet().stream()
                .sorted(java.util.Map.Entry.<Long,java.math.BigDecimal>comparingByValue().reversed()).toList();
            var presentedTotal=java.math.BigDecimal.ZERO;
            for (var item:ordered) {
                var category=app.data.category(item.getKey());
                String label=detail.getValue()!=null && detail.getValue().id()==category.id() ?
                    "Собственные расходы" : category.name();
                legend.getChildren().add(categoryRow(label,app.money(item.getValue()),chart.getData().size()));
                chart.getData().add(new PieChart.Data(label,item.getValue().doubleValue()));
                presentedTotal=presentedTotal.add(item.getValue());
            }
            pieTotal.setText(app.money(presentedTotal));
            chartCenter.setVisible(!ordered.isEmpty());
            legendScroll.setVisible(!ordered.isEmpty());
            legendScroll.setManaged(!ordered.isEmpty());
            empty.setVisible(ordered.isEmpty());
        };
        var filters=card(
            row(new Label("С"),from,new Label("По"),until,button("Месяц",() -> {
                LocalDate now=LocalDate.now();
                setDate(from,now.withDayOfMonth(1)); setDate(until,now); update.run();
            }),button("Год",() -> {
                LocalDate now=LocalDate.now();
                setDate(from,now.withDayOfYear(1)); setDate(until,now); update.run();
            })),
            row(person,detail,emphasized("Применить",update),button("Вся семья и все категории",() -> {
                person.setValue(null); detail.setValue(null); update.run();
            })));
        attempt(update);
        return scroll(page("Статистика",filters,totals,card(label("Расходы по категориям","section-title"),figures)));
    }

    private static HBox categoryRow(String title,String value,int color) {
        var marker=new Region();
        marker.getStyleClass().addAll("legend-dot","series-"+color%8);
        var name=label(title,"legend-name");
        name.setWrapText(true);
        name.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(name,Priority.ALWAYS);
        var amount=label(value,"legend-value");
        amount.setMinWidth(Region.USE_PREF_SIZE);
        var row=new HBox(9,marker,name,amount);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("legend-row");
        return row;
    }
}
