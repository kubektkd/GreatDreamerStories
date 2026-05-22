package atomiccode.greatDreamerStories.decorations;

import com.badlogic.gdx.graphics.glutils.ShapeRenderer;

import java.awt.*;

public class Snowflake {
    private float x, y;
    private float velocityX, velocityY;
    private float rotation;
    private float rotationSpeed;
    private float size;
    private final float baseAlpha;
    private float alpha;
    private boolean isActive;

    /** Layout Y (top-down): fade begins here, as a fraction of viewport height. */
    private static final float FADE_START_Y_FRACTION = 0.48f;
    /** Fully transparent by this Y fraction — above the bottom edge so flakes do not vanish too low. */
    private static final float FADE_END_Y_FRACTION = 0.88f;
    
    // Snowflake appearance constants
    private static final float MIN_SIZE = 2.0f;
    private static final float MAX_SIZE = 6.0f;
    private static final float MIN_VELOCITY_Y = 20.0f;
    private static final float MAX_VELOCITY_Y = 60.0f;
    private static final float MIN_VELOCITY_X = -10.0f;
    private static final float MAX_VELOCITY_X = 10.0f;
    private static final float MIN_ROTATION_SPEED = -2.0f;
    private static final float MAX_ROTATION_SPEED = 2.0f;
    public Snowflake(float x, float y) {
        this.x = x;
        this.y = y;
        
        // Randomize properties
        this.velocityX = MIN_VELOCITY_X + (float) Math.random() * (MAX_VELOCITY_X - MIN_VELOCITY_X);
        this.velocityY = MIN_VELOCITY_Y + (float) Math.random() * (MAX_VELOCITY_Y - MIN_VELOCITY_Y);
        this.rotation = (float) (Math.random() * 360);
        this.rotationSpeed = MIN_ROTATION_SPEED + (float) Math.random() * (MAX_ROTATION_SPEED - MIN_ROTATION_SPEED);
        this.size = MIN_SIZE + (float) Math.random() * (MAX_SIZE - MIN_SIZE);
        this.baseAlpha = 0.8f + (float) Math.random() * 0.2f;
        this.alpha = baseAlpha;
        this.isActive = true;
    }
    
    public void update(float deltaTime, int viewportHeight) {
        if (!isActive || viewportHeight <= 0) {
            return;
        }

        x += velocityX * deltaTime;
        y += velocityY * deltaTime;

        rotation += rotationSpeed * deltaTime;
        if (rotation > 360) {
            rotation -= 360;
        }
        if (rotation < 0) {
            rotation += 360;
        }

        velocityX += (float) (Math.sin(y * 0.01) * 5.0 * deltaTime);
        velocityX = Math.max(MIN_VELOCITY_X, Math.min(MAX_VELOCITY_X, velocityX));

        float fadeStartY = viewportHeight * FADE_START_Y_FRACTION;
        float fadeEndY = viewportHeight * FADE_END_Y_FRACTION;
        if (y >= fadeStartY) {
            float span = Math.max(1f, fadeEndY - fadeStartY);
            float t = Math.min(1f, (y - fadeStartY) / span);
            float visibility = fadeVisibility(t);
            alpha = baseAlpha * visibility;
        } else {
            alpha = baseAlpha;
        }

        if (y > viewportHeight + size) {
            alpha = 0f;
            isActive = false;
        }
    }

    /**
     * Smooth alpha along the fade path: stays near full opacity early, eases out gently (smoothstep on 1→0).
     * Previous curve used (1−t)³ which dropped to ~12% visibility halfway through the zone — felt abrupt.
     */
    private static float fadeVisibility(float t) {
        float u = 1f - t;
        return u * u * (3f - 2f * u);
    }
    
    public void render(Graphics2D g2d) {
        if (!isActive || alpha <= 0) return;
        
        // Save current transform
        Graphics2D g = (Graphics2D) g2d.create();
        
        // Set alpha for transparency
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
        
        // Move to snowflake position and rotate
        g.translate(x, y);
        g.rotate(Math.toRadians(rotation));
        
        // Draw snowflake as a simple 6-pointed star
        g.setColor(Color.WHITE);
        drawSnowflake(g, size);
        
        // Restore transform
        g.dispose();
    }
    
    private void drawSnowflake(Graphics2D g, float size) {
        // Draw a simple 6-pointed snowflake
        int[] xPoints = new int[12];
        int[] yPoints = new int[12];
        
        float halfSize = size / 2;
        
        // Create 6-pointed star pattern
        for (int i = 0; i < 6; i++) {
            double angle1 = i * Math.PI / 3;
            double angle2 = (i + 0.5) * Math.PI / 3;
            
            xPoints[i * 2] = (int) (Math.cos(angle1) * size);
            yPoints[i * 2] = (int) (Math.sin(angle1) * size);
            
            xPoints[i * 2 + 1] = (int) (Math.cos(angle2) * halfSize);
            yPoints[i * 2 + 1] = (int) (Math.sin(angle2) * halfSize);
        }
        
        g.fillPolygon(xPoints, yPoints, 12);
    }

    /** LibGDX draw scale: float arms + soft glow read larger than Java2D int {@code fillPolygon}. */
    private static final float DRAW_SIZE_SCALE = 0.82f;
    private static final float GLOW_SIZE_SCALE = 1.10f;
    /** Two-pass glow+fill stacks; scales keep perceived alpha ~0.35–0.55 vs harsh 1,1,1. */
    private static final float GLOW_ALPHA_SCALE = 0.10f;
    private static final float FILL_ALPHA_SCALE = 0.42f;
    private static final float SNOW_R = 0.88f;
    private static final float SNOW_G = 0.92f;
    private static final float SNOW_B = 0.96f;

    /** Top-left layout coordinates (y down); {@code viewportHeight} converts to LibGDX bottom-left space. */
    public void render(ShapeRenderer shapes, int viewportHeight) {
        if (!isActive || alpha <= 0) {
            return;
        }
        float drawSize = size * DRAW_SIZE_SCALE;
        drawFilledSnowflake(shapes, viewportHeight, drawSize * GLOW_SIZE_SCALE, alpha * GLOW_ALPHA_SCALE);
        drawFilledSnowflake(shapes, viewportHeight, drawSize, alpha * FILL_ALPHA_SCALE);
    }

    /** Filled 6-point star (same geometry as {@link #drawSnowflake(Graphics2D, float)}), fan-triangulated from center. */
    private void drawFilledSnowflake(ShapeRenderer shapes, int viewportHeight, float drawSize, float drawAlpha) {
        if (drawAlpha <= 0f) {
            return;
        }

        float rad = (float) Math.toRadians(rotation);
        float cos = (float) Math.cos(rad);
        float sin = (float) Math.sin(rad);
        float halfSize = drawSize / 2f;

        float centerDrawX = x;
        float centerDrawY = viewportHeight - y;

        float[] rimX = new float[12];
        float[] rimY = new float[12];

        for (int i = 0; i < 6; i++) {
            double angle1 = i * Math.PI / 3;
            double angle2 = (i + 0.5) * Math.PI / 3;

            float[][] points = {
                    {(float) (int) (Math.cos(angle1) * drawSize), (float) (int) (Math.sin(angle1) * drawSize)},
                    {(float) (int) (Math.cos(angle2) * halfSize), (float) (int) (Math.sin(angle2) * halfSize)},
            };
            for (int p = 0; p < 2; p++) {
                float lx = points[p][0];
                float ly = points[p][1];
                float wx = x + lx * cos - ly * sin;
                float wy = y + lx * sin + ly * cos;
                int idx = i * 2 + p;
                rimX[idx] = wx;
                rimY[idx] = viewportHeight - wy;
            }
        }

        shapes.setColor(SNOW_R, SNOW_G, SNOW_B, drawAlpha);
        for (int i = 0; i < 12; i++) {
            int next = (i + 1) % 12;
            shapes.triangle(centerDrawX, centerDrawY, rimX[i], rimY[i], rimX[next], rimY[next]);
        }
    }

    public boolean isActive() {
        return isActive;
    }
    
    public float getY() {
        return y;
    }
    
    public void setActive(boolean active) {
        this.isActive = active;
    }
}
