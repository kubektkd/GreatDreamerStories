package atomiccode.greatDreamerStories;

import atomiccode.greatDreamerStories.configs.EngineConfigs_Build;

public class Launcher {

    public static void main(String[] args) {
        // GLFW owns the main thread (-XstartOnFirstThread on macOS). A display-backed AWT
        // toolkit on that same thread deadlocks the loop on the first Java2D screen.
        System.setProperty("java.awt.headless", "true");
        Game.launch(new EngineConfigs_Build(GameVersion.CURRENT));
    }
}