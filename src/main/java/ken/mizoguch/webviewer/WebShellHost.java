package ken.mizoguch.webviewer;

import ken.mizoguch.ladders.LadderTheme;

/**
 * Internal host bridge allowing {@link StageSettingsPlugin} to inspect and update
 * shell-level UI state owned by {@link DesignWebController}.
 */
interface WebShellHost {

    String getTheme();

    boolean setTheme(String theme);

    double getZoom();

    void setZoom(double zoom);

    boolean isToolbarVisible();

    void setToolbarVisible(boolean visible);

    boolean isStatusBarVisible();

    void setStatusBarVisible(boolean visible);

    void reload();

    void goHome();

    String getPluginsJson();

    LadderTheme currentTheme();
}
