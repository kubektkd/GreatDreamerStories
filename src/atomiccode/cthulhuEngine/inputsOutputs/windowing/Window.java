package atomiccode.cthulhuEngine.inputsOutputs.windowing;

import atomiccode.cthulhuEngine.engineMain.engine.EngineConfigs;

/**
 * Logical viewport size for legacy layout code. The OS window is owned by LibGDX;
 * an AWT {@code Canvas} is not created, so Java2D can stay headless beside GLFW.
 */
public class Window {
    public enum Mode {
        FULLSCREEN,
        MAXIMIZED,
        WINDOWED
    }

    private int width;
    private int height;

    public Window(EngineConfigs configs) {
        width = configs.resolution.getWidth();
        height = configs.resolution.getHeight();
    }

    public void setMode(Mode mode) {
        // Window mode is now controlled by LibGDX's Lwjgl3ApplicationConfiguration.
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public void resize(int width, int height) {
        this.width = width;
        this.height = height;
    }

    public Object getFrame() {
        return null;
    }
}
