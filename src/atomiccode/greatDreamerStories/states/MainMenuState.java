package atomiccode.greatDreamerStories.states;

import atomiccode.cthulhuEngine.inputsOutputs.stateControl.State;
import atomiccode.cthulhuEngine.engineMain.engine.Engine;
import atomiccode.cthulhuEngine.engineMain.engine.EngineFiles;
import atomiccode.cthulhuEngine.engineMain.engine.EngineRenderContext;
import atomiccode.greatDreamerStories.Game;
import atomiccode.greatDreamerStories.GamePreferences;
import atomiccode.greatDreamerStories.decorations.Mist;
import atomiccode.greatDreamerStories.decorations.Snowflake;
import atomiccode.cthulhuEngine.ui.Button;
import atomiccode.cthulhuEngine.ui.layout.UiAlign;
import atomiccode.cthulhuEngine.ui.layout.UiLayoutContext;
import atomiccode.cthulhuEngine.ui.layout.UiRect;
import atomiccode.cthulhuEngine.ui.layout.UiStackLayout;
import atomiccode.greatDreamerStories.i18n.GameTexts;
import atomiccode.greatDreamerStories.ui.GreatDreamerTheme;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Cursor;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.graphics.GL20;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.event.KeyEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Main menu uses LibGDX rendering only (same rationale as {@link SplashState} on macOS).
 * {@link Button} is kept for hit-testing and actions; drawing uses SpriteBatch / ShapeRenderer.
 */
public class MainMenuState implements State {

    private static final AtomicBoolean PREWARM_STARTED = new AtomicBoolean(false);
    private static final AtomicBoolean MUSIC_PREWARM_STARTED = new AtomicBoolean(false);

    private static final String MENU_BG_PATH = "backgrounds/menu/main-menu-bg.jpg";
    private static final String GAME_LOGO_PATH = "logos/game-logo-white.png";
    private static final String COC_LOGO_PATH = "logos/coc-logo-white.png";

    private static final String[] TEXTURE_PATHS = {MENU_BG_PATH, GAME_LOGO_PATH, COC_LOGO_PATH};
    private static final Texture[] cachedTextures = new Texture[TEXTURE_PATHS.length];
    private static final PendingPixmap[] pendingPixmaps = new PendingPixmap[TEXTURE_PATHS.length];

    /** Decode menu assets while splash is showing; GL upload happens on the main thread. */
    public static void prewarmBitmapsAsync() {
        if (!PREWARM_STARTED.compareAndSet(false, true)) {
            return;
        }
        for (int i = 0; i < TEXTURE_PATHS.length; i++) {
            startAsyncPixmapLoad(i);
        }
    }

    /** LibGDX audio must run on the GLFW thread; call from {@code Gdx.app.postRunnable} during splash. */
    public static void prewarmMenuMusicOnMainThread() {
        if (!MUSIC_PREWARM_STARTED.compareAndSet(false, true)) {
            return;
        }
        try {
            File audioFile = EngineFiles.getResourceFile("sound/Barghest_Fell.ogg");
            if (audioFile.exists()) {
                Engine.instance().audioManager.loadAudio("background_music", audioFile.getAbsolutePath());
            }
        } catch (Exception e) {
            System.err.println("Menu music prewarm failed: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static void startAsyncPixmapLoad(int index) {
        if (cachedTextures[index] != null || pendingPixmaps[index] != null) {
            return;
        }
        File file = EngineFiles.getResourceFile(TEXTURE_PATHS[index]);
        if (!file.exists()) {
            System.err.println("Menu asset not found: " + file.getAbsolutePath());
            return;
        }
        PendingPixmap pending = new PendingPixmap();
        pendingPixmaps[index] = pending;
        String absolutePath = file.getAbsolutePath();
        Thread loader = new Thread(() -> decodePixmap(pending, absolutePath), "menu-pixmap-" + index);
        loader.setDaemon(true);
        loader.start();
    }

    private static void decodePixmap(PendingPixmap pending, String absolutePath) {
        try {
            pending.pixmap = new Pixmap(Gdx.files.absolute(absolutePath));
        } catch (Exception e) {
            pending.failed = true;
            System.err.println("Error decoding menu asset " + absolutePath + ": " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static void uploadReadyTextures() {
        for (int i = 0; i < pendingPixmaps.length; i++) {
            PendingPixmap pending = pendingPixmaps[i];
            if (pending == null || cachedTextures[i] != null) {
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
            cachedTextures[i] = new Texture(pixmap, true);
            configureMenuTexture(cachedTextures[i]);
            pixmap.dispose();
            pending.pixmap = null;
            pendingPixmaps[i] = null;
        }
    }

    private static int viewportWidth() {
        return Engine.instance().getWidth();
    }

    private static int viewportHeight() {
        return Engine.instance().getHeight();
    }

    private static void configureMenuTexture(Texture texture) {
        texture.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
    }

    private static final int MENU_BUTTON_WIDTH = 200;
    private static final int MENU_BUTTON_HEIGHT = 50;
    private static final int MENU_BUTTON_GAP = 20;
    private static final int MENU_BUTTON_FONT_SIZE = 18;
    private static final int MENU_VERSION_FONT_SIZE = 14;
    private static final int MENU_TITLE_FALLBACK_FONT_SIZE = 48;
    private static final String MENU_TITLE_FALLBACK = "Great Dreamer Stories";

    private Button startButton, settingsButton, exitButton;
    private int selectedIndex = 0;
    private Button[] menuButtons;

    private float logoAnimationTime = 0.0f;
    private float logoAnimationOffsetY = 0.0f;
    private float logoAnimationOffsetX = 0.0f;
    private final float LOGO_ANIMATION_SPEED = 1.0f;
    private final float LOGO_ANIMATION_AMPLITUDE_Y = 10.0f;
    private final float LOGO_ANIMATION_AMPLITUDE_X = 3.0f;

    private ArrayList<Snowflake> snowflakes;
    private float snowflakeSpawnTimer = 0.0f;
    private final float SNOWFLAKE_SPAWN_INTERVAL = 0.5f;
    private final int MAX_SNOWFLAKES = 20;

    private ArrayList<Mist> mistParticles;
    private float mistSpawnTimer = 0.0f;
    private final float MIST_SPAWN_INTERVAL = 2.0f;
    private final int MAX_MIST_PARTICLES = 25;

    private int atmosphereLastViewportW = -1;
    private int atmosphereLastViewportH = -1;

    private BitmapFont buttonFont;
    private BitmapFont versionFont;
    private BitmapFont titleFont;
    private final GlyphLayout glyphLayout = new GlyphLayout();

    @Override
    public int getPriority() {
        return 1;
    }

    @Override
    public void onEnter() {
        uploadReadyTextures();
        for (int i = 0; i < TEXTURE_PATHS.length; i++) {
            if (cachedTextures[i] == null) {
                startAsyncPixmapLoad(i);
            }
        }

        loadBackgroundMusic();

        snowflakes = new ArrayList<>();
        mistParticles = new ArrayList<>();
        spawnInitialMist();

        startButton = new Button(0, 0, MENU_BUTTON_WIDTH, MENU_BUTTON_HEIGHT, GameTexts.tr("main_menu.start_game"));
        settingsButton = new Button(0, 0, MENU_BUTTON_WIDTH, MENU_BUTTON_HEIGHT, GameTexts.tr("main_menu.settings"));
        exitButton = new Button(0, 0, MENU_BUTTON_WIDTH, MENU_BUTTON_HEIGHT, GameTexts.tr("main_menu.exit"));

        Color normalColor = new Color(50, 50, 50, 200);
        Color hoverColor = new Color(70, 70, 70, 200);
        Color pressedColor = new Color(30, 30, 30, 200);
        Color textColor = Color.WHITE;

        startButton.setColors(normalColor, hoverColor, pressedColor, textColor);
        settingsButton.setColors(normalColor, hoverColor, pressedColor, textColor);
        exitButton.setColors(normalColor, hoverColor, pressedColor, textColor);

        startButton.setOnClick(() -> Engine.instance().stateProcessor.setState(new CharacterSelectState()));
        settingsButton.setOnClick(() -> Engine.instance().stateProcessor.setState(new SettingsState()));
        exitButton.setOnClick(() -> Engine.instance().requestClose());

        menuButtons = new Button[]{startButton, settingsButton, exitButton};
        for (int i = 0; i < menuButtons.length; i++) {
            menuButtons[i].setSelected(i == selectedIndex);
        }

        syncAtmosphereViewportCache();
    }

    @Override
    public void resize(int width, int height) {
        if (width <= 0 || height <= 0) {
            return;
        }
        if (width == atmosphereLastViewportW && height == atmosphereLastViewportH) {
            return;
        }
        rematerializeAtmosphericDecorAfterViewportChange();
        syncAtmosphereViewportCache();
    }

    private void rematerializeAtmosphericDecorAfterViewportChange() {
        if (mistParticles != null) {
            mistParticles.clear();
            mistSpawnTimer = 0f;
            spawnInitialMist();
        }
        if (snowflakes != null) {
            snowflakes.clear();
            snowflakeSpawnTimer = 0f;
        }
    }

    private void syncAtmosphereViewportCache() {
        atmosphereLastViewportW = viewportWidth();
        atmosphereLastViewportH = viewportHeight();
    }

    private void loadBackgroundMusic() {
        try {
            File audioFile = EngineFiles.getResourceFile("sound/Barghest_Fell.ogg");
            if (audioFile.exists()) {
                Engine.instance().audioManager.loadAudio("background_music", audioFile.getAbsolutePath());
                float menuVol = GamePreferences.getMenuMusicVolume();
                Engine.instance().audioManager.playMusicWithFade("background_music", menuVol);
            } else {
                System.err.println("Background music file not found: " + audioFile.getAbsolutePath());
            }
        } catch (Exception e) {
            System.err.println("Error loading background music: " + e.getMessage());
            e.printStackTrace();
        }
    }

    @Override
    public void onExit() {
        buttonFont = null;
        versionFont = null;
        titleFont = null;
    }

    @Override
    public void tick() {
        float deltaTime = Engine.instance().getDeltaSeconds();
        logoAnimationTime += deltaTime * LOGO_ANIMATION_SPEED;
        logoAnimationOffsetY = (float) Math.sin(logoAnimationTime) * LOGO_ANIMATION_AMPLITUDE_Y;
        logoAnimationOffsetX = (float) Math.sin(logoAnimationTime * 0.6 + 1.2) * LOGO_ANIMATION_AMPLITUDE_X;

        updateSnowflakes(deltaTime);
        updateMist(deltaTime);

        if (Engine.instance().keyboard.keyJustPressed(KeyEvent.VK_UP)) {
            selectedIndex = (selectedIndex - 1 + menuButtons.length) % menuButtons.length;
        }
        if (Engine.instance().keyboard.keyJustPressed(KeyEvent.VK_DOWN)) {
            selectedIndex = (selectedIndex + 1) % menuButtons.length;
        }
        if (Engine.instance().keyboard.keyJustPressed(KeyEvent.VK_ENTER)) {
            menuButtons[selectedIndex].click();
        }
        if (Engine.instance().keyboard.keyJustPressed(KeyEvent.VK_ESCAPE)) {
            Engine.instance().requestClose();
        }
    }

    private void updateSnowflakes(float deltaTime) {
        if (snowflakes == null) {
            return;
        }
        snowflakeSpawnTimer += deltaTime;
        if (snowflakeSpawnTimer >= SNOWFLAKE_SPAWN_INTERVAL && snowflakes.size() < MAX_SNOWFLAKES) {
            float spawnX = (float) (Math.random() * viewportWidth());
            snowflakes.add(new Snowflake(spawnX, -20.0f));
            snowflakeSpawnTimer = 0.0f;
        }

        Iterator<Snowflake> iterator = snowflakes.iterator();
        while (iterator.hasNext()) {
            Snowflake snowflake = iterator.next();
            snowflake.update(deltaTime, viewportHeight());
            if (!snowflake.isActive()) {
                iterator.remove();
            }
        }
    }

    private void spawnInitialMist() {
        if (mistParticles == null) {
            return;
        }
        int windowWidth = viewportWidth();
        int windowHeight = viewportHeight();
        int initialMistCount = 15 + (int) (Math.random() * 6);

        for (int i = 0; i < initialMistCount; i++) {
            float mistX;
            float random = (float) Math.random();

            if (random < 0.6f) {
                float centerStart = windowWidth * 0.4f;
                float centerEnd = windowWidth * 0.6f;
                mistX = centerStart + (float) (Math.random() * (centerEnd - centerStart));
            } else if (random < 0.8f) {
                float leftEnd = windowWidth * 0.25f;
                mistX = (float) (Math.random() * leftEnd);
            } else {
                float rightStart = windowWidth * 0.75f;
                mistX = rightStart + (float) (Math.random() * (windowWidth - rightStart));
            }

            float mistY = windowHeight - 100.0f + (float) (Math.random() * 100.0f);
            mistParticles.add(new Mist(mistX, mistY));
        }
    }

    private void updateMist(float deltaTime) {
        if (mistParticles == null) {
            return;
        }
        mistSpawnTimer += deltaTime;
        if (mistSpawnTimer >= MIST_SPAWN_INTERVAL && mistParticles.size() < MAX_MIST_PARTICLES) {
            int windowWidth = viewportWidth();
            int windowHeight = viewportHeight();
            float spawnX = Math.random() < 0.5 ? 0.0f : windowWidth;
            float spawnY = windowHeight - 50.0f + (float) (Math.random() * 50.0f);
            mistParticles.add(new Mist(spawnX, spawnY));
            mistSpawnTimer = 0.0f;
        }

        Iterator<Mist> iterator = mistParticles.iterator();
        while (iterator.hasNext()) {
            Mist mist = iterator.next();
            mist.update(deltaTime);
            if (!mist.isActive()) {
                iterator.remove();
            }
        }
    }

    @Override
    public void update() {
        uploadReadyTextures();
        updateLayout(viewportWidth(), viewportHeight());

        int mouseX = Engine.instance().mouse.getX();
        int mouseY = Engine.instance().mouse.getY();
        boolean mousePressed = Engine.instance().mouse.isLeftPressed();

        for (Button button : menuButtons) {
            button.update(mouseX, mouseY, mousePressed);
        }

        for (int i = 0; i < menuButtons.length; i++) {
            menuButtons[i].setSelected(i == selectedIndex);
            menuButtons[i].setKeyboardFocusRing(i == selectedIndex);
        }
    }

    @Override
    public Cursor.SystemCursor getUiSystemCursor(int mx, int my) {
        if (menuButtons == null) {
            return Cursor.SystemCursor.Arrow;
        }
        for (Button b : menuButtons) {
            if (b.contains(mx, my)) {
                return Cursor.SystemCursor.Hand;
            }
        }
        return Cursor.SystemCursor.Arrow;
    }

    private void updateLayout(int viewportWidth, int viewportHeight) {
        if (menuButtons == null) {
            return;
        }

        UiLayoutContext context = new UiLayoutContext(viewportWidth, viewportHeight);
        int menuAnchorX = MainMenuLayout.horizontalAnchorPx(context.viewportWidth);
        int stackHeight = MENU_BUTTON_HEIGHT * menuButtons.length + MENU_BUTTON_GAP * (menuButtons.length - 1);
        int stackOriginY = MainMenuLayout.stackAreaOriginY(context.viewportHeight);
        UiRect stackArea = new UiRect(menuAnchorX - MENU_BUTTON_WIDTH / 2, stackOriginY,
                MENU_BUTTON_WIDTH, stackHeight);
        UiStackLayout buttonStack = new UiStackLayout(UiStackLayout.Direction.VERTICAL, MENU_BUTTON_GAP,
                UiAlign.STRETCH, UiAlign.START);
        UiRect[] buttonRects = buttonStack.layout(stackArea, MENU_BUTTON_WIDTH, MENU_BUTTON_HEIGHT, menuButtons.length);

        for (int i = 0; i < menuButtons.length; i++) {
            menuButtons[i].x = buttonRects[i].x;
            menuButtons[i].y = buttonRects[i].y;
        }
    }

    @Override
    public void render(EngineRenderContext context) {
        int windowWidth = context.getWidth();
        int windowHeight = context.getHeight();
        if (windowWidth <= 0 || windowHeight <= 0) {
            return;
        }

        updateLayout(windowWidth, windowHeight);

        Texture background = cachedTextures[0];
        if (background != null) {
            drawCoverTexture(context.batch, windowWidth, windowHeight, background, 1f);
        } else {
            context.shapes.begin(ShapeRenderer.ShapeType.Filled);
            context.shapes.setColor(20f / 255f, 20f / 255f, 40f / 255f, 1f);
            context.shapes.rect(0, 0, windowWidth, windowHeight);
            context.shapes.end();
        }

        int anchorX = MainMenuLayout.horizontalAnchorPx(windowWidth);
        int gapAboveStack = MainMenuLayout.gapBetweenLogoBottomAndStackTop(windowHeight);
        int stackTopForLogo = menuButtons != null ? startButton.y : MainMenuLayout.fallbackStackTopY(windowHeight);
        int menuColumnCenter = menuButtons != null ? startButton.x + MENU_BUTTON_WIDTH / 2 : anchorX;

        Texture gameLogo = cachedTextures[1];
        if (gameLogo != null) {
            Dimension logoDraw = MainMenuLayout.scaledLogoDrawSize(
                    windowWidth, windowHeight, gameLogo.getWidth(), gameLogo.getHeight(), MENU_BUTTON_WIDTH);
            float logoX = menuColumnCenter - logoDraw.width / 2f + logoAnimationOffsetX;
            float logoTop = stackTopForLogo - gapAboveStack - logoDraw.height + logoAnimationOffsetY;
            logoTop = Math.max(MainMenuLayout.LOGO_TOP_MIN_MARGIN_PX, logoTop);
            drawTextureTopLeft(context.batch, windowHeight, gameLogo, logoX, logoTop, logoDraw.width, logoDraw.height, 1f);
        } else {
            drawTitleFallback(context.batch, windowWidth, windowHeight, menuColumnCenter, stackTopForLogo, gapAboveStack);
        }

        Texture cocLogo = cachedTextures[2];
        if (cocLogo != null) {
            float scale = 0.5f;
            float sw = cocLogo.getWidth() * scale;
            float sh = cocLogo.getHeight() * scale;
            float cocTop = windowHeight - sh - 20f;
            drawTextureTopLeft(context.batch, windowHeight, cocLogo, 20f, cocTop, sw, sh, 1f);
        }

        if (menuButtons != null) {
            ensureFonts();
            for (Button button : menuButtons) {
                renderLibGdxButton(context, button, windowHeight);
            }
        }

        drawVersionText(context.batch, windowWidth, windowHeight);

        renderSnowflakes(context, windowHeight);
        renderMist(context, windowHeight);
    }

    private void renderSnowflakes(EngineRenderContext context, int windowHeight) {
        if (snowflakes == null || snowflakes.isEmpty()) {
            return;
        }
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        context.shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (Snowflake snowflake : snowflakes) {
            snowflake.render(context.shapes, windowHeight);
        }
        context.shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);
    }

    private void renderMist(EngineRenderContext context, int windowHeight) {
        if (mistParticles == null || mistParticles.isEmpty()) {
            return;
        }
        context.batch.begin();
        for (Mist mist : mistParticles) {
            mist.render(context.batch, windowHeight);
        }
        context.batch.end();
    }

    /** MainMenuLayout / {@link Button} use top-left origin (y down); SpriteBatch/ShapeRenderer use bottom-left y. */
    private static float layoutTopToDrawY(int viewportHeight, float topY, float height) {
        return viewportHeight - topY - height;
    }

    private static float layoutBaselineToDrawY(int viewportHeight, float baselineFromTop) {
        return viewportHeight - baselineFromTop;
    }

    private void ensureFonts() {
        if (buttonFont == null) {
            buttonFont = GreatDreamerTheme.archiveBitmapFont(MENU_BUTTON_FONT_SIZE);
        }
        if (versionFont == null) {
            versionFont = GreatDreamerTheme.archiveBitmapFont(MENU_VERSION_FONT_SIZE);
        }
        if (titleFont == null) {
            titleFont = GreatDreamerTheme.titleBitmapFont(MENU_TITLE_FALLBACK_FONT_SIZE);
        }
    }

    private void drawTitleFallback(SpriteBatch batch, int windowWidth, int windowHeight, int menuColumnCenter,
                                   int stackTopForLogo, int gapAboveStack) {
        ensureFonts();
        glyphLayout.setText(titleFont, MENU_TITLE_FALLBACK);
        float textTop = stackTopForLogo - gapAboveStack - titleFont.getCapHeight() + logoAnimationOffsetY;
        textTop = Math.max(MainMenuLayout.LOGO_TOP_MIN_MARGIN_PX, textTop);
        float textX = menuColumnCenter - glyphLayout.width / 2f + logoAnimationOffsetX;
        float baselineFromTop = textTop + titleFont.getAscent();
        float drawY = layoutBaselineToDrawY(windowHeight, baselineFromTop);
        batch.begin();
        titleFont.setColor(1f, 1f, 1f, 1f);
        titleFont.draw(batch, MENU_TITLE_FALLBACK, textX, drawY);
        batch.end();
    }

    private void renderLibGdxButton(EngineRenderContext context, Button button, int viewportHeight) {
        int mx = Engine.instance().mouse.getX();
        int my = Engine.instance().mouse.getY();
        boolean hovered = button.contains(mx, my);
        Color bg = (button.isSelected() || hovered)
                ? new Color(70, 70, 70, 200)
                : new Color(50, 50, 50, 200);

        float drawY = layoutTopToDrawY(viewportHeight, button.y, MENU_BUTTON_HEIGHT);

        context.shapes.begin(ShapeRenderer.ShapeType.Filled);
        context.shapes.setColor(bg.getRed() / 255f, bg.getGreen() / 255f, bg.getBlue() / 255f, bg.getAlpha() / 255f);
        context.shapes.rect(button.x, drawY, MENU_BUTTON_WIDTH, MENU_BUTTON_HEIGHT);
        context.shapes.end();

        context.shapes.begin(ShapeRenderer.ShapeType.Line);
        float br = button.isSelected() ? 0.85f : 0.5f;
        context.shapes.setColor(br, br, br, 1f);
        context.shapes.rect(button.x, drawY, MENU_BUTTON_WIDTH, MENU_BUTTON_HEIGHT);
        if (button.isSelected()) {
            context.shapes.setColor(0.96f, 0.96f, 0.93f, 0.78f);
            context.shapes.rect(button.x + 1, drawY + 1, MENU_BUTTON_WIDTH - 2, MENU_BUTTON_HEIGHT - 2);
        }
        context.shapes.end();

        String label = buttonLabel(button);
        glyphLayout.setText(buttonFont, label);
        float textX = button.x + (MENU_BUTTON_WIDTH - glyphLayout.width) / 2f;
        // Match Java2D Button centering intent using measured glyph bounds (not raw ascent alone).
        float baselineFromTop = button.y + (MENU_BUTTON_HEIGHT - glyphLayout.height) / 2f + buttonFont.getAscent();
        float textDrawY = layoutBaselineToDrawY(viewportHeight, baselineFromTop);
        context.batch.begin();
        buttonFont.setColor(1f, 1f, 1f, 1f);
        buttonFont.draw(context.batch, label, textX, textDrawY);
        context.batch.end();
    }

    /** Button has no text getter; mirror labels from construction order via known instances. */
    private String buttonLabel(Button button) {
        if (button == startButton) {
            return GameTexts.tr("main_menu.start_game");
        }
        if (button == settingsButton) {
            return GameTexts.tr("main_menu.settings");
        }
        if (button == exitButton) {
            return GameTexts.tr("main_menu.exit");
        }
        return "";
    }

    private void drawVersionText(SpriteBatch batch, int windowWidth, int windowHeight) {
        ensureFonts();
        String version = Game.getInstance().getVersion();
        String versionText = "Version " + (version != null ? version : "Unknown");
        glyphLayout.setText(versionFont, versionText);
        float x = windowWidth - glyphLayout.width - 15f;
        float baselineFromTop = windowHeight - 15f;
        float drawY = layoutBaselineToDrawY(windowHeight, baselineFromTop);
        batch.begin();
        versionFont.setColor(0.78f, 0.78f, 0.78f, 1f);
        versionFont.draw(batch, versionText, x, drawY);
        batch.end();
    }

    private static void drawCoverTexture(SpriteBatch batch, int windowWidth, int windowHeight, Texture texture, float alpha) {
        int tw = texture.getWidth();
        int th = texture.getHeight();
        float scale = Math.max((float) windowWidth / tw, (float) windowHeight / th);
        float sw = tw * scale;
        float sh = th * scale;
        float x = (windowWidth - sw) / 2f;
        float topY = (windowHeight - sh) / 2f;
        drawTextureTopLeft(batch, windowHeight, texture, x, topY, sw, sh, alpha);
    }

    private static void drawTextureTopLeft(SpriteBatch batch, int viewportHeight, Texture texture,
                                         float topLeftX, float topLeftY, float w, float h, float alpha) {
        float drawY = layoutTopToDrawY(viewportHeight, topLeftY, h);
        batch.begin();
        batch.setColor(1f, 1f, 1f, alpha);
        batch.draw(texture, topLeftX, drawY, w, h);
        batch.setColor(1f, 1f, 1f, 1f);
        batch.end();
    }

    @Override
    public void dispose() {
        onExit();
    }

    private static final class PendingPixmap {
        volatile Pixmap pixmap;
        volatile boolean failed;
    }
}
