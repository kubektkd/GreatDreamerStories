package atomiccode.greatDreamerStories.states;

import atomiccode.cthulhuEngine.engineMain.engine.EngineFiles;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;

import java.io.File;

/**
 * Decodes splash JPEGs on background threads and uploads {@link Texture}s on the main thread.
 * Started from {@link atomiccode.greatDreamerStories.Game#create()} so the first frame is less likely
 * to show fallback text before the logo is ready.
 */
public final class SplashTextureCache {

    public static final String[] SPLASH_PATHS = {
            "splash/splashscreen-logo.jpg",
            "splash/splashscreen.jpg"
    };

    private static final Texture[] textures = new Texture[SPLASH_PATHS.length];
    private static final PendingPixmap[] pendingPixmaps = new PendingPixmap[SPLASH_PATHS.length];

    private static boolean decodeStarted;

    private SplashTextureCache() {
    }

    public static void startAsyncDecode() {
        if (decodeStarted) {
            return;
        }
        decodeStarted = true;
        for (int i = 0; i < SPLASH_PATHS.length; i++) {
            startAsyncPixmapLoad(i);
        }
    }

    public static Texture getTexture(int index) {
        return textures[index];
    }

    public static boolean isReady(int index) {
        return textures[index] != null;
    }

    public static boolean hasFailed(int index) {
        PendingPixmap pending = pendingPixmaps[index];
        return pending != null && pending.failed;
    }

    /** OpenGL {@link Texture} creation must stay on the LibGDX main thread. */
    public static void uploadReadyTextures() {
        for (int i = 0; i < pendingPixmaps.length; i++) {
            PendingPixmap pending = pendingPixmaps[i];
            if (pending == null || textures[i] != null) {
                continue;
            }
            if (pending.failed) {
                pendingPixmaps[i] = null;
                continue;
            }
            Pixmap pixmap = pending.pixmap;
            if (pixmap == null) {
                continue;
            }
            textures[i] = new Texture(pixmap);
            textures[i].setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            pixmap.dispose();
            pending.pixmap = null;
            pendingPixmaps[i] = null;
        }
    }

    public static void dispose() {
        for (int i = 0; i < textures.length; i++) {
            if (textures[i] != null) {
                textures[i].dispose();
                textures[i] = null;
            }
            PendingPixmap pending = pendingPixmaps[i];
            if (pending != null && pending.pixmap != null) {
                pending.pixmap.dispose();
                pending.pixmap = null;
            }
            pendingPixmaps[i] = null;
        }
        decodeStarted = false;
    }

    private static void startAsyncPixmapLoad(int index) {
        if (textures[index] != null || pendingPixmaps[index] != null) {
            return;
        }
        File file = EngineFiles.getResourceFile(SPLASH_PATHS[index]);
        if (!file.exists()) {
            System.err.println("Splash image not found: " + file.getAbsolutePath());
            return;
        }
        PendingPixmap pending = new PendingPixmap();
        pendingPixmaps[index] = pending;
        String absolutePath = file.getAbsolutePath();
        Thread loader = new Thread(() -> decodeSplashPixmap(pending, absolutePath), "splash-pixmap-" + index);
        loader.setDaemon(true);
        loader.start();
    }

    private static void decodeSplashPixmap(PendingPixmap pending, String absolutePath) {
        try {
            pending.pixmap = new Pixmap(Gdx.files.absolute(absolutePath));
        } catch (Exception e) {
            pending.failed = true;
            System.err.println("Error decoding splash " + absolutePath + ": " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static final class PendingPixmap {
        volatile Pixmap pixmap;
        volatile boolean failed;
    }
}
