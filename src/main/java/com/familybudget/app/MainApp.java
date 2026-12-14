package com.familybudget.app;

import com.familybudget.controller.MainController;
import com.familybudget.repository.Database;
import com.familybudget.ui.ThemeManager;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

public class MainApp extends Application {
    @Override public void start(Stage stage) {
        ThemeManager themes=new ThemeManager();
        try {
            String override=System.getenv("FAMILYBUDGET_DB");
            Path file=override==null ? Path.of(System.getProperty("user.home"),".familybudget","budget.db") : Path.of(override);
            Database db=new Database(file);
            db.initialize();
            if (override==null) secureDefaultDatabase(file);
            BorderPane root=FXMLLoader.load(getClass().getResource("/fxml/main-view.fxml"));
            themes.attach(root);
            MainController controller=new MainController(root,db,themes);
            controller.open();
            Scene scene=new Scene(root,1200,820);
            stage.setTitle("FamilyBudget — Семейный бюджет");
            stage.setScene(scene);
            stage.setMinWidth(820);
            stage.setMinHeight(570);
            stage.show();
        } catch(Exception e) {
            System.getLogger("FamilyBudget").log(System.Logger.Level.ERROR,"Ошибка запуска",e);
            var alert=new Alert(Alert.AlertType.ERROR,"Не удалось открыть FamilyBudget. "+e.getMessage());
            alert.setTitle("Ошибка запуска");
            alert.setHeaderText("FamilyBudget");
            themes.attach(alert.getDialogPane());
            alert.showAndWait();
        }
    }
    private static void secureDefaultDatabase(Path file) throws java.io.IOException {
        if (!file.getFileSystem().supportedFileAttributeViews().contains("posix")
                || Files.isSymbolicLink(file.getParent()) || Files.isSymbolicLink(file)) return;
        if (Files.getPosixFilePermissions(file.getParent()).equals(PosixFilePermissions.fromString("rwx------"))
                && Files.getPosixFilePermissions(file).equals(PosixFilePermissions.fromString("rw-------"))) return;
        if (Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)) {
            Files.setPosixFilePermissions(file.getParent(),PosixFilePermissions.fromString("rwx------"));
            Files.setPosixFilePermissions(file,PosixFilePermissions.fromString("rw-------"));
        }
    }
    public static void main(String[] args) { launch(args); }
}
