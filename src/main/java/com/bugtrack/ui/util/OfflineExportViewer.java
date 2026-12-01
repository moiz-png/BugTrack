package com.bugtrack.ui.util;

import com.bugtrack.ui.AppContext;
import com.bugtrack.ui.Navigator;
import com.bugtrack.ui.Session;
import com.bugtrack.ui.model.OfflineExportView;
import com.bugtrack.ui.model.UserView;
import java.io.File;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextArea;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * Exports bugs to an offline file and opens such files read-only (FR-35). Opening needs no login or database.
 */
public final class OfflineExportViewer {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final FileChooser.ExtensionFilter SER =
            new FileChooser.ExtensionFilter("BugTrack offline export", "*.ser");

    private OfflineExportViewer() {
    }

    /**
     * Asks where to save, then exports the given bugs.
     *
     * @param bugIds the bugs to export; if empty, the user is asked to select some
     * @param owner  the window the file dialog belongs to
     */
    public static void export(List<Long> bugIds, Window owner) {
        if (bugIds.isEmpty()) {
            Dialogs.info("Export offline", "Select one or more bugs first (Ctrl+click or Shift+click).");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export bugs for offline reading");
        chooser.getExtensionFilters().add(SER);
        chooser.setInitialFileName("bugtrack-bugs-" + LocalDate.now() + ".ser");
        File target = chooser.showSaveDialog(owner);
        if (target == null) {
            return;
        }
        UserView actor = Session.user();
        Async.run(() -> {
            AppContext.backend().exportOfflineBugs(bugIds, actor, target);
            return target;
        }, file -> Dialogs.info("Export offline", bugIds.size() + (bugIds.size() == 1 ? " bug" : " bugs")
                + " exported to " + file.getAbsolutePath()
                + ". Open it with \"Open offline export\" in BugTrack on any computer, even without a database."));
    }

    /**
     * Asks for an export file and shows it read-only.
     *
     * @param owner the window the file dialog belongs to
     */
    public static void open(Window owner) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Open offline export");
        chooser.getExtensionFilters().add(SER);
        File source = chooser.showOpenDialog(owner);
        if (source == null) {
            return;
        }
        Async.run(() -> AppContext.backend().openOfflineExport(source), export -> show(export, source, owner));
    }

    private static void show(OfflineExportView export, File source, Window owner) {
        ListView<OfflineExportView.Bug> list = new ListView<>();
        list.getItems().setAll(export.bugs());
        list.setPrefWidth(300);

        TextArea details = new TextArea();
        details.setEditable(false);
        details.setWrapText(true);
        list.getSelectionModel().selectedItemProperty().addListener((obs, old, bug) ->
                details.setText(bug == null ? "" : bug.details()));
        list.getSelectionModel().selectFirst();

        Label header = new Label("Read-only offline export · " + export.bugs().size() + " bug(s) · exported "
                + TIME.format(export.exportedAt()) + " by " + export.exportedBy());
        header.getStyleClass().add("muted");
        header.setWrapText(true);
        Label file = new Label(source.getAbsolutePath());
        file.getStyleClass().add("hint");

        SplitPane split = new SplitPane(list, details);
        split.setDividerPositions(0.32);
        BorderPane root = new BorderPane(split);
        VBox top = new VBox(4, header, file);
        top.setPadding(new Insets(0, 0, 10, 0));
        root.setTop(top);
        root.setPadding(new Insets(14));

        Scene scene = new Scene(root, 920, 600);
        scene.getStylesheets().setAll(Navigator.stylesheets());
        Stage stage = new Stage();
        if (owner != null) {
            stage.initOwner(owner);
        }
        stage.setTitle("BugTrack - Offline export (read-only)");
        stage.setScene(scene);
        stage.show();
    }
}
