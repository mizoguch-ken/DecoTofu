/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.decotofu;

import ken.mizoguch.webviewer.DesignWebController;
import ken.mizoguch.webviewer.WebSslTrust;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

/**
 *
 * @author mizoguch-ken
 */
public class DecoTofu extends Application {

    private DesignWebController controller_;

    private static List<Image> loadIcons(String... paths) {
        List<Image> icons = new ArrayList<>();
        for (String path : paths) {
            try (InputStream stream = DecoTofu.class.getResourceAsStream(path)) {
                if (stream != null) {
                    icons.add(new Image(stream));
                }
            } catch (IOException ignored) {
            }
        }
        return List.copyOf(icons);
    }

    @Override
    public void start(Stage stage) throws Exception {
        WebSslTrust.installDefaultIfEnabled();
        JavaLibrary.setClassName(this.getClass().getSimpleName());

        List<Image> icons = loadIcons(
                "/icons/icon_016.png",
                "/icons/icon_032.png",
                "/icons/icon_048.png",
                "/icons/icon_128.png",
                "/icons/icon_256.png",
                "/icons/icon_512.png");

        FXMLLoader loader = new FXMLLoader(this.getClass().getResource("/fxml/DesignWeb.fxml"));
        Parent root = loader.load();
        controller_ = loader.getController();
        Scene scene = new Scene(root);
        stage.setScene(scene);
        if (!icons.isEmpty()) {
            stage.getIcons().addAll(icons);
        }
        controller_.startUp(stage, icons);
        stage.show();
    }

    @Override
    public void stop() {
        if (controller_ != null) {
            controller_.cleanUp();
        }
        Platform.exit();
    }

    /**
     * @param args the command line arguments
     */
    public static void main(String[] args) {
        WebSslTrust.installDefaultIfEnabled();
        launch(args);
    }
}
