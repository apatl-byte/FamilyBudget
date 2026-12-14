package com.familybudget.ui;

import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.value.ObservableValue;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;
import javafx.scene.Parent;
import javafx.scene.control.Dialog;
import javafx.stage.Window;

import java.util.Objects;
import java.util.Optional;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

public final class ThemeManager {
    public enum Mode {
        LIGHT("Светлая"), DARK("Тёмная"), SYSTEM("Системная");
        private final String label;
        Mode(String label) { this.label=label; }
        @Override public String toString() { return label; }
    }

    private static final String MODE_KEY="colorMode";
    private static final String[] PALETTES={"theme-light","theme-dark"};
    private static final String CSS=Objects.requireNonNull(ThemeManager.class.getResource("/css/budget.css")).toExternalForm();
    private final Preferences preferences;
    private final ObservableValue<ColorScheme> system;
    private final ReadOnlyObjectWrapper<Mode> mode=new ReadOnlyObjectWrapper<>();
    private final ReadOnlyObjectWrapper<ColorScheme> palette=new ReadOnlyObjectWrapper<>();
    private final ChangeListener<ColorScheme> systemListener=(value,previous,next) -> updatePalette();

    public ThemeManager() {
        this(Preferences.userNodeForPackage(ThemeManager.class),Platform.getPreferences().colorSchemeProperty());
    }

    public ThemeManager(Preferences preferences,ObservableValue<ColorScheme> system) {
        this.preferences=preferences;
        this.system=system;
        try { mode.set(Mode.valueOf(preferences.get(MODE_KEY,Mode.SYSTEM.name()))); }
        catch (IllegalArgumentException ex) { mode.set(Mode.SYSTEM); }
        updatePalette();
        system.addListener(new WeakChangeListener<>(systemListener));
    }

    public Mode mode() { return mode.get(); }
    public ReadOnlyObjectProperty<Mode> modeProperty() { return mode.getReadOnlyProperty(); }
    public ReadOnlyObjectProperty<ColorScheme> paletteProperty() { return palette.getReadOnlyProperty(); }

    public void select(Mode selection) throws BackingStoreException {
        Objects.requireNonNull(selection);
        if (selection==mode()) return;
        preferences.put(MODE_KEY,selection.name());
        try {
            preferences.flush();
        } catch (BackingStoreException e) {
            preferences.put(MODE_KEY,mode().name());
            throw e;
        }
        mode.set(selection);
        updatePalette();
    }

    private void updatePalette() {
        palette.set(switch (mode()) {
            case LIGHT -> ColorScheme.LIGHT;
            case DARK -> ColorScheme.DARK;
            case SYSTEM -> system.getValue()==ColorScheme.DARK ? ColorScheme.DARK : ColorScheme.LIGHT;
        });
    }

    public void attach(Parent root) {
        root.getProperties().put(ThemeManager.class,this);
        root.getStylesheets().add(CSS);
        paint(root);
        palette.addListener((value,old,current) -> paint(root));
    }

    private void paint(Parent root) {
        root.getStyleClass().removeAll(PALETTES);
        root.getStyleClass().add(palette.get()==ColorScheme.DARK ? PALETTES[1] : PALETTES[0]);
    }

    public static <T> Optional<T> show(Dialog<T> dialog) {
        Window owner=Window.getWindows().stream().filter(Window::isFocused).findFirst().orElseGet(() ->
            Window.getWindows().stream().filter(window -> window.isShowing() && window.getScene()!=null &&
                window.getScene().getRoot().getProperties().containsKey(ThemeManager.class)).findFirst().orElse(null));
        if (owner==null || owner.getScene()==null) return dialog.showAndWait();

        Object theme=owner.getScene().getRoot().getProperties().get(ThemeManager.class);
        if (!(theme instanceof ThemeManager manager)) return dialog.showAndWait();

        dialog.initOwner(owner);
        var pane=dialog.getDialogPane();
        pane.getProperties().put(ThemeManager.class,manager);
        pane.getStylesheets().add(CSS);
        manager.paint(pane);
        ChangeListener<ColorScheme> listener=(value,old,current) -> manager.paint(pane);
        manager.palette.addListener(listener);
        try { return dialog.showAndWait(); }
        finally { manager.palette.removeListener(listener); }
    }
}
