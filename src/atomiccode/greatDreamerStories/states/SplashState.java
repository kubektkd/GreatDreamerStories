package atomiccode.greatDreamerStories.states;

import atomiccode.cthulhuEngine.inputsOutputs.stateControl.State;
import atomiccode.cthulhuEngine.engineMain.engine.Engine;
import atomiccode.cthulhuEngine.engineMain.engine.EngineRenderContext;
import atomiccode.greatDreamerStories.i18n.GameTexts;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;

import java.awt.event.KeyEvent;

/**
 * Splash screens use LibGDX rendering only. The default {@link State#render(EngineRenderContext)}
 * path uses Java2D → AWT, which can freeze the LWJGL main loop on macOS after the first frame.
 */
public class SplashState implements State {

    private static final int SLIDE_DURATION_MS = 2000;
    private static final int FADE_DURATION_MS = 500;
    private static final int MAX_SESSION_MS = 8000;

    private enum SlidePhase {
        HOLD,
        FADE_OUT,
        FADE_IN
    }

    private final GlyphLayout glyphLayout = new GlyphLayout();

    private int slideIndex;
    private SlidePhase slidePhase = SlidePhase.HOLD;
    private long phaseStartedAtMs;
    private long sessionStartedAtMs;
    private Texture activeTexture;
    private BitmapFont loadingFont;
    private boolean skipArmed;
    private boolean waitingForFirstTexture;

    @Override
    public int getPriority() {
        return 0;
    }

    @Override
    public void onEnter() {
        SplashTextureCache.startAsyncDecode();
        slideIndex = 0;
        slidePhase = SlidePhase.HOLD;
        sessionStartedAtMs = System.currentTimeMillis();
        phaseStartedAtMs = sessionStartedAtMs;
        skipArmed = false;
        waitingForFirstTexture = !SplashTextureCache.isReady(0);
        MainMenuState.prewarmBitmapsAsync();
        Gdx.app.postRunnable(MainMenuState::prewarmMenuMusicOnMainThread);
        refreshActiveTexture();
    }

    @Override
    public void onExit() {
        if (loadingFont != null) {
            loadingFont.dispose();
            loadingFont = null;
        }
        SplashTextureCache.dispose();
    }

    @Override
    public void tick() {
    }

    @Override
    public void update() {
        SplashTextureCache.uploadReadyTextures();
        refreshActiveTexture();

        long now = System.currentTimeMillis();

        if (isSkipPressed()) {
            goToMainMenu();
            return;
        }

        if (now - sessionStartedAtMs >= MAX_SESSION_MS) {
            goToMainMenu();
            return;
        }

        if (waitingForFirstTexture) {
            if (SplashTextureCache.isReady(0)) {
                waitingForFirstTexture = false;
                phaseStartedAtMs = now;
            } else {
                return;
            }
        }

        long phaseElapsed = now - phaseStartedAtMs;

        switch (slidePhase) {
            case HOLD -> {
                if (phaseElapsed >= SLIDE_DURATION_MS) {
                    if (slideIndex + 1 < SplashTextureCache.SPLASH_PATHS.length) {
                        beginFadeOut(now);
                    } else {
                        goToMainMenu();
                    }
                }
            }
            case FADE_OUT -> {
                if (phaseElapsed >= FADE_DURATION_MS) {
                    slideIndex++;
                    refreshActiveTexture();
                    beginFadeIn(now);
                }
            }
            case FADE_IN -> {
                if (phaseElapsed >= FADE_DURATION_MS) {
                    slidePhase = SlidePhase.HOLD;
                    phaseStartedAtMs = now;
                }
            }
        }
    }

    private void refreshActiveTexture() {
        activeTexture = SplashTextureCache.getTexture(slideIndex);
    }

    private void beginFadeOut(long now) {
        slidePhase = SlidePhase.FADE_OUT;
        phaseStartedAtMs = now;
    }

    private void beginFadeIn(long now) {
        slidePhase = SlidePhase.FADE_IN;
        phaseStartedAtMs = now;
    }

    private float slideAlpha() {
        long elapsed = System.currentTimeMillis() - phaseStartedAtMs;
        float progress = Math.min(1f, (float) elapsed / FADE_DURATION_MS);
        return switch (slidePhase) {
            case HOLD -> 1f;
            case FADE_OUT -> 1f - progress;
            case FADE_IN -> progress;
        };
    }

    private boolean isSkipPressed() {
        if (!skipArmed) {
            skipArmed = true;
            return false;
        }
        if (Gdx.input.justTouched()) {
            return true;
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.SPACE)
                || Gdx.input.isKeyJustPressed(Input.Keys.ENTER)
                || Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            return true;
        }
        return Engine.instance().keyboard.keyJustPressed(KeyEvent.VK_SPACE)
                || Engine.instance().keyboard.keyJustPressed(KeyEvent.VK_ENTER)
                || Engine.instance().keyboard.keyJustPressed(KeyEvent.VK_ESCAPE);
    }

    private void goToMainMenu() {
        Engine.instance().stateProcessor.setState(new MainMenuState());
    }

    @Override
    public void render(EngineRenderContext context) {
        int w = context.getWidth();
        int h = context.getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        context.shapes.begin(ShapeRenderer.ShapeType.Filled);
        context.shapes.setColor(0f, 0f, 0f, 1f);
        context.shapes.rect(0, 0, w, h);
        context.shapes.end();

        float alpha = slideAlpha();
        if (activeTexture != null && alpha > 0f) {
            drawTexture(context.batch, w, h, activeTexture, alpha);
        } else if (shouldShowLoadingFallback()) {
            drawLoadingText(context.batch, w, h);
        }
    }

    /** Black screen while decoding; fallback text only when load failed or session timed out on a missing asset. */
    private boolean shouldShowLoadingFallback() {
        if (slidePhase == SlidePhase.FADE_OUT) {
            return false;
        }
        return SplashTextureCache.hasFailed(slideIndex);
    }

    private static void drawTexture(SpriteBatch batch, int windowWidth, int windowHeight, Texture texture, float alpha) {
        int tw = texture.getWidth();
        int th = texture.getHeight();
        float scale = Math.max((float) windowWidth / tw, (float) windowHeight / th);
        float sw = tw * scale;
        float sh = th * scale;
        float x = (windowWidth - sw) / 2f;
        float y = (windowHeight - sh) / 2f;
        batch.begin();
        batch.setColor(1f, 1f, 1f, alpha);
        batch.draw(texture, x, y, sw, sh);
        batch.setColor(1f, 1f, 1f, 1f);
        batch.end();
    }

    private void drawLoadingText(SpriteBatch batch, int windowWidth, int windowHeight) {
        if (loadingFont == null) {
            loadingFont = new BitmapFont();
        }
        String message = GameTexts.tr("splash.title");
        String loadingMessage = GameTexts.tr("splash.loading");
        batch.begin();
        loadingFont.setColor(1f, 1f, 1f, 1f);
        glyphLayout.setText(loadingFont, message);
        float x = (windowWidth - glyphLayout.width) / 2f;
        float y = windowHeight / 2f;
        loadingFont.draw(batch, message, x, y);
        loadingFont.draw(batch, loadingMessage, x + 75f, y - 35f);
        batch.end();
    }
}
