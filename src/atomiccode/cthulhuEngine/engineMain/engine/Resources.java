package atomiccode.cthulhuEngine.engineMain.engine;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.assets.AssetManager;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter;

import javax.imageio.*;
import java.awt.Image;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.io.File;
import java.io.IOException;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.Map;
import java.util.HashMap;

public class Resources {
    private final AssetManager assetManager = new AssetManager();
    private final Map<String, Image> images = new HashMap<>();
    /** TrueType loads are expensive; {@link #getFont} is called from hot render paths (e.g. every stat row). */
    private final Map<String, Font> fontCache = new HashMap<>();
    /** LibGDX glyph atlases; keyed like {@link #getFont}. */
    private final Map<String, BitmapFont> bitmapFontCache = new HashMap<>();

    /** Polish UI strings on top of LibGDX default glyph set. */
    private static final String BITMAP_FONT_EXTRA_CHARS = "ąćęłńóśźżĄĆĘŁŃÓŚŹŻ";

    public Texture getTexture(String path) {
        if (!assetManager.isLoaded(path, Texture.class)) {
            assetManager.load(path, Texture.class);
            assetManager.finishLoadingAsset(path);
        }
        Texture texture = assetManager.get(path, Texture.class);
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        return texture;
    }

    public FileHandle internal(String path) {
        return Gdx.files.internal(path);
    }

    public Image getImage(String path) {
        return images.computeIfAbsent(path, p -> loadImage(p));
    }

    private Image loadImage(String path) {
        try {
            return ImageIO.read(new File(EngineFiles.RES_FOLDER, path));
        } catch (IOException e) {
            throw new RuntimeException("Failed to load image: " + path, e);
        }
    }

    /**
     * Cached Milonga / Special Elite (etc.) bitmap font with linear filtering and full hinting.
     * Paths are relative to {@code res/fonts/}, same as {@link #getFont}.
     */
    public BitmapFont getBitmapFont(String fontPath, int size) {
        String key = "gdx\u0001" + fontPath + '\u0001' + size;
        BitmapFont cached = bitmapFontCache.get(key);
        if (cached != null) {
            return cached;
        }
        BitmapFont loaded = loadBitmapFontUncached(fontPath, size);
        bitmapFontCache.put(key, loaded);
        return loaded;
    }

    private BitmapFont loadBitmapFontUncached(String fontPath, int size) {
        try {
            File fontFile = EngineFiles.getResourceFile("fonts/" + fontPath);
            if (!fontFile.exists()) {
                System.err.println("Font file not found: " + fontFile.getAbsolutePath() + ", using default BitmapFont");
                return new BitmapFont();
            }
            FreeTypeFontGenerator generator =
                    new FreeTypeFontGenerator(Gdx.files.absolute(fontFile.getAbsolutePath()));
            FreeTypeFontParameter param = new FreeTypeFontParameter();
            param.size = size;
            param.characters = FreeTypeFontGenerator.DEFAULT_CHARS + BITMAP_FONT_EXTRA_CHARS;
            param.minFilter = Texture.TextureFilter.Linear;
            param.magFilter = Texture.TextureFilter.Linear;
            param.hinting = FreeTypeFontGenerator.Hinting.Full;
            param.kerning = true;
            BitmapFont font = generator.generateFont(param);
            generator.dispose();
            return font;
        } catch (Exception e) {
            System.err.println("Error loading FreeType font " + fontPath + ": " + e.getMessage() + ", using default BitmapFont");
            return new BitmapFont();
        }
    }

    public Font getFont(String fontPath, int size) {
        String key = fontPath + '\u0001' + size;
        Font cached = fontCache.get(key);
        if (cached != null) {
            return cached;
        }
        Font loaded = loadFontUncached(fontPath, size);
        fontCache.put(key, loaded);
        return loaded;
    }

    private Font loadFontUncached(String fontPath, int size) {
        try {
            File fontFile = EngineFiles.getResourceFile("fonts/" + fontPath);
            if (fontFile.exists()) {
                try (InputStream fontStream = new FileInputStream(fontFile)) {
                    Font customFont = Font.createFont(Font.TRUETYPE_FONT, fontStream);
                    return customFont.deriveFont(Font.PLAIN, size);
                }
            }
            System.err.println("Font file not found: " + fontFile.getAbsolutePath() + ", using Arial fallback");
            return new Font("Arial", Font.PLAIN, size);
        } catch (Exception e) {
            System.err.println("Error loading custom font: " + e.getMessage() + ", using Arial fallback");
            return new Font("Arial", Font.PLAIN, size);
        }
    }
    
    /**
     * Applies high-quality defaults for legacy Java2D screens. Important for scaled
     * {@code drawImage} (backgrounds, logos): without interpolation/render-quality hints,
     * scaling stays effectively nearest-neighbour and looks harsher than typical Swing output.
     */
    public static void configureJava2DPipeline(Graphics2D g2d) {
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2d.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2d.setRenderingHint(RenderingHints.KEY_COLOR_RENDERING, RenderingHints.VALUE_COLOR_RENDER_QUALITY);
        g2d.setRenderingHint(RenderingHints.KEY_ALPHA_INTERPOLATION, RenderingHints.VALUE_ALPHA_INTERPOLATION_QUALITY);
        g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2d.setRenderingHint(RenderingHints.KEY_DITHERING, RenderingHints.VALUE_DITHER_ENABLE);
    }

    public static void enableAntialiasing(Graphics2D g2d) {
        configureJava2DPipeline(g2d);
    }

    public void dispose() {
        assetManager.dispose();
        images.clear();
        fontCache.clear();
        for (BitmapFont font : bitmapFontCache.values()) {
            font.dispose();
        }
        bitmapFontCache.clear();
    }

}
