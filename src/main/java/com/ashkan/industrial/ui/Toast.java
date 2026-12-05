package com.ashkan.industrial.ui;

import javafx.animation.FadeTransition;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

public final class Toast {
    private Toast() {}

    public static void show(Scene scene, String message, boolean success) {
        if (!(scene.getRoot() instanceof StackPane root)) return;
        Label label = new Label(message);
        label.getStyleClass().add(success ? "toast-success" : "toast-error");
        StackPane.setAlignment(label, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(label, new javafx.geometry.Insets(0, 26, 26, 0));
        root.getChildren().add(label);
        FadeTransition fade = new FadeTransition(Duration.millis(250), label);
        fade.setFromValue(1);
        fade.setToValue(0);
        fade.setDelay(Duration.seconds(2.4));
        fade.setOnFinished(e -> root.getChildren().remove(label));
        fade.play();
    }
}
