package com.ashkan.industrial.ui;

import javafx.scene.Scene;
import java.net.URL;

public final class ThemeManager {
    private static final String LIGHT = "/theme-light.css";
    private static final String DARK = "/theme-dark.css";
    private ThemeManager() {}

    public static void apply(Scene scene, boolean dark) {
        scene.getStylesheets().clear();
        URL css = ThemeManager.class.getResource(dark ? DARK : LIGHT);
        if (css != null) scene.getStylesheets().add(css.toExternalForm());
    }
}
