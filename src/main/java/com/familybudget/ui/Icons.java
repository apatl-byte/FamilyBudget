package com.familybudget.ui;

import javafx.scene.Group;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;

public enum Icons {
    HOME(new int[][]{{2,8,9,2,16,8},{4,7,4,16,8,16,8,11,11,11,11,16,14,16,14,7}}),
    ADD(new int[][]{{9,3,9,15},{3,9,15,9}}),
    HISTORY(new int[][]{{4,3,14,3,14,16,4,16,4,3},{7,7,11,7},{7,10,11,10},{7,13,10,13}}),
    CHART(new int[][]{{3,3,3,15,16,15},{6,12,6,9},{10,12,10,5},{14,12,14,7}}),
    CATEGORIES(new int[][]{{3,3,7,3,7,7,3,7,3,3},{11,3,15,3,15,7,11,7,11,3},
        {3,11,7,11,7,15,3,15,3,11},{11,11,15,11,15,15,11,15,11,11}}),
    PEOPLE(new int[][]{{5,8,3,6,3,4,5,2,7,4,7,6,5,8},{1,15,1,13,3,11,7,11,9,13,9,15},
        {12,2,14,4,14,6,12,8},{12,11,15,11,17,13,17,15}}),
    SETTINGS(new int[][]{{3,5,15,5},{3,9,15,9},{3,13,15,13},{7,3,7,7},{11,7,11,11},{6,11,6,15}}),
    WALLET(new int[][]{{15,6,15,3,4,3,2,5,2,15,16,15,16,6,4,6,2,5},{16,9,11,9,11,12,16,12}}),
    INCOME(new int[][]{{14,4,4,14,4,7},{4,14,11,14}}),
    EXPENSE(new int[][]{{4,14,14,4,7,4},{14,4,14,11}}),
    TRANSFER(new int[][]{{2,6,15,6,12,3},{16,12,3,12,6,15}}),
    ALERT(new int[][]{{9,3,9,10},{9,14,9,15}}),
    CONFIRM(new int[][]{{5,5,7,3,11,3,13,5,13,7,9,10,9,11},{9,14,9,15}});

    private final int[][] strokes;
    Icons(int[][] strokes) { this.strokes=strokes; }

    public Group graphic() {
        var path=new Path();
        for (int[] points:strokes) {
            path.getElements().add(new MoveTo(points[0],points[1]));
            for (int i=2;i<points.length;i+=2) path.getElements().add(new LineTo(points[i],points[i+1]));
        }
        path.getStyleClass().add("line-icon");
        path.setFill(null);
        path.setStrokeLineCap(StrokeLineCap.ROUND);
        path.setStrokeLineJoin(StrokeLineJoin.ROUND);
        var icon=new Group(path);
        icon.setMouseTransparent(true);
        return icon;
    }
}
