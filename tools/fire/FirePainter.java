import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * Paints Lumen's realistic fire into the fire sheet (the user, 2 Jan 2027, with three photos of real fire: "fire is still
 * wrong ... make them realistic", and "Also apply it to Lorien legacies"): fire as light, not outlined shapes. Many thin
 * tongues rise, curl, tear off and fade, joined low down into one bright mass; white-yellow at the root, yellow and
 * orange through the middle, deep orange-red and see-through at the tips, dark gaps between them.
 *
 * <p>How: turbulence (periodic gradient noise, several sizes) streams upward, faster the higher it is, as hot gas
 * accelerates, and is pushed sideways by a slower, larger swirl, which curls the tongues. Subtracted from a body of heat
 * that is full at the root and gone at a height that itself rises and falls along the fire, it leaves flame where heat
 * is left: the shapes come out of it, nothing is drawn round them. Every noise repeats across the cell and over the
 * loop, so the loop has no seam in time, and the blaze none across either. Pure Java, no libraries (the system's Python
 * has no numpy, and in pure Python this would take hours).
 *
 * <p>Run it AFTER tools/gen_fire.py, from the project folder: {@code java tools/fire/FirePainter.java}. It reads the
 * fire_fx.png gen_fire.py wrote and paints over two parts of it (premultiplied, as the rest):
 * <ul>
 *   <li>the burning blocks' blaze (piece 28), its bottom-left quarter: 16 frames of 128 x 128, four across
 *   (FireRender.flow, frames Flames.BLAZE and on);</li>
 *   <li>the flame tongue, row 0 of the 64-pixel cells: eight stages of one lick of flame, born, licking up, breaking
 *   off and dying (Flames.tongue).</li>
 * </ul>
 * {@code ... preview <file>} writes a picture of them over black and over a sky, for looking at.
 */
public final class FirePainter {
    static final int FRAMES = 16, BLAZE = 128, CELL = 64;
    static final String SHEET = "src/main/resources/assets/lorienlegacies/textures/effect/fire_fx.png";

    /** Gradient noise about -1 to 1 that repeats every {@code px} along x and {@code py} along y (whole numbers, up to 256). */
    static final class Noise {
        final int[] p = new int[512];
        final double[] gx = new double[256], gy = new double[256];

        Noise(long seed) {
            Random r = new Random(seed);
            int[] q = new int[256];
            for (int i = 0; i < 256; i++) {
                q[i] = i;
            }
            for (int i = 255; i > 0; i--) {
                int j = r.nextInt(i + 1);
                int s = q[i];
                q[i] = q[j];
                q[j] = s;
            }
            for (int i = 0; i < 512; i++) {
                p[i] = q[i & 255];
            }
            for (int i = 0; i < 256; i++) {
                double a = r.nextDouble() * Math.PI * 2;
                gx[i] = Math.cos(a);
                gy[i] = Math.sin(a);
            }
        }

        double n(double x, double y, int px, int py) {
            int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
            double fx = x - x0, fy = y - y0;
            int ix0 = Math.floorMod(x0, px), iy0 = Math.floorMod(y0, py);
            int ix1 = (ix0 + 1) % px, iy1 = (iy0 + 1) % py;
            double u = fade(fx), v = fade(fy);
            double a = g(ix0, iy0, fx, fy), b = g(ix1, iy0, fx - 1, fy);
            double c = g(ix0, iy1, fx, fy - 1), d = g(ix1, iy1, fx - 1, fy - 1);
            return lerp(v, lerp(u, a, b), lerp(u, c, d)) * 1.41;
        }

        private double g(int ix, int iy, double dx, double dy) {
            int h = p[p[ix & 255] + (iy & 255)];
            return gx[h] * dx + gy[h] * dy;
        }

        /** Several sizes of it, each half as strong and twice as fine; repeats as {@link #n} does. */
        double fbm(double x, double y, int px, int py, int octaves) {
            double sum = 0, amp = 1, norm = 0;
            int f = 1;
            for (int o = 0; o < octaves; o++) {
                sum += amp * n(x * f, y * f, px * f, py * f);
                norm += amp;
                amp *= 0.5;
                f *= 2;
            }
            return sum / norm;
        }
    }

    static final Noise TURB = new Noise(1101), SWIRL_X = new Noise(2202), SWIRL_Y = new Noise(3303), TALL = new Noise(4404),
            FINE = new Noise(5505);

    /**
     * The fire's heat at u (-1 to 1 across), v (0 at the root, 1 at the top), at t (0 to 1 through the loop): above 0
     * is flame. {@code wide}: the wide fire, else the single fire (narrowing as it rises, tallest in its middle).
     * Noise units: the cell is 6 across and 4 up at the coarsest size.
     */
    static double heat(double u, double v, double t, boolean wide, int salt) {
        double X = (u + 1) * 5 + salt * 0.37;
        // hot gas speeds up as it rises: the noise is read on a stretched height, so what's high moves faster
        double Y = Math.pow(v, 0.8) * 4;
        // the slow, large swirl that curls the tongues, stronger higher up; it drifts up once a loop
        double sx = SWIRL_X.fbm(X * 0.2, Y * 0.5 - t * 2, 2, 2, 3);
        double sy = SWIRL_Y.fbm(X * 0.2 + 0.5, Y * 0.5 - t * 2 + 0.5, 2, 2, 3);
        double Xw = X + sx * (0.6 + 2.4 * v);
        double Yw = Y + sy * 0.5;
        // the turbulence itself, streaming up two of its heights a loop (Lorien's loop is 16 frames, about a second)
        double n = TURB.fbm(Xw, Yw - t * 8, 10, 4, 5);
        // how high the fire reaches here: rising and falling along it, over the loop
        double reach = wide ? 0.5 + 0.46 * TALL.fbm(X * 0.4, t * 4, 4, 4, 3) : 0.62 + 0.24 * TALL.fbm(X * 0.4, t * 4, 4, 4, 3);
        double h = 1 - v / Math.max(0.2, reach);
        // fine flicker at the edges
        double fine = FINE.fbm(Xw * 2, Yw * 2 - t * 16, 20, 8, 3);
        // the body is full of structure right down to the root, not a solid block of heat
        double T = h * 0.95 + n * (0.5 + 0.9 * v) + fine * (0.08 + 0.12 * v);
        if (wide) {
            // soft sides, so the fire beside it runs into it
            T -= Math.pow(smooth(0.72, 1.0, Math.abs(u)), 1.5) * 1.4;
        } else {
            double half = 0.78 * (1 - 0.6 * v);
            T -= smooth(half * 0.55, half + 0.25, Math.abs(u)) * 1.3;
            T += (1 - Math.abs(u)) * 0.15 * (1 - v);
        }
        // a soft, uneven root, not a hard line where it stands (it meets what burns as a glow, never an edge)
        T -= smooth(0.24, 0.0, v + n * 0.09) * 0.95;
        return T;
    }

    /** Premultiplied colour of fire with heat T (above 0), as r, g, b, a in 0 to 1. */
    static double[] colour(double T, double v) {
        double heat = clamp(T * 1.4) * (1 - 0.22 * v);
        heat = clamp(heat);
        double[] c = ramp(heat);
        double show = smooth(0.0, 0.28, T);
        double light = show * (0.5 + 0.95 * heat);
        double a = show * (0.5 + 0.45 * heat);
        return new double[]{c[0] * light, c[1] * light, c[2] * light, a};
    }

    /** Fire's colours by heat, as hot gas glows: dark red, deep orange, orange, yellow, nearly white. */
    static double[] ramp(double h) {
        double[][] stops = {{0.00, 0.62, 0.10, 0.01}, {0.22, 0.92, 0.24, 0.02}, {0.45, 1.00, 0.45, 0.05}, {0.68, 1.00, 0.68, 0.16},
                {0.86, 1.00, 0.86, 0.42}, {1.00, 1.00, 0.96, 0.78}};
        for (int i = 1; i < stops.length; i++) {
            if (h <= stops[i][0]) {
                double k = (h - stops[i - 1][0]) / (stops[i][0] - stops[i - 1][0]);
                return new double[]{lerp(k, stops[i - 1][1], stops[i][1]), lerp(k, stops[i - 1][2], stops[i][2]), lerp(k, stops[i - 1][3], stops[i][3])};
            }
        }
        return new double[]{1, 0.97, 0.82};
    }

    /** One blaze frame, w x h, premultiplied ARGB; painted with 3 x 3 samples a pixel. */
    static int[] blaze(int w, int h, int f) {
        double t = f / (double) FRAMES;
        return paint(w, h, (u, v) -> heat(u, v, t, true, 0), 1);
    }

    /**
     * Stage {@code s} (0 to 7) of one lick of flame: it is born low and dim, licks up to its full height, then its root
     * cools and the flame breaks off and rises, thinning into wisps as it dies.
     */
    static int[] tongue(int s) {
        double[] reach = {0.5, 0.75, 0.92, 1.0, 0.97, 0.9, 0.8, 0.7};
        double[] show = {0.8, 1.0, 1.0, 1.0, 0.95, 0.85, 0.7, 0.52};
        double[] cut = {0, 0, 0, 0, 0.05, 0.12, 0.2, 0.28};
        double t = s / 8.0;
        return paint(CELL, CELL, (u, v) -> {
            double vv = v / reach[s];
            if (vv > 1.2) {
                return -1;
            }
            double T = heat(u, vv * 0.92, t, false, 5 + s);
            // its root cooling away as it breaks off
            return T - smooth(cut[s] + 0.12, cut[s] - 0.04, v) * (cut[s] > 0 ? 1.2 : 0);
        }, show[s]);
    }

    interface Field {
        double at(double u, double v);
    }

    static int[] paint(int w, int h, Field field, double strength) {
        int[] out = new int[w * h];
        int ss = 3;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double r = 0, g = 0, b = 0, a = 0;
                for (int sy = 0; sy < ss; sy++) {
                    for (int sx = 0; sx < ss; sx++) {
                        double u = ((x + (sx + 0.5) / ss) / w) * 2 - 1;
                        double v = 1 - (y + (sy + 0.5) / ss) / h;
                        double T = field.at(u, v);
                        if (T > 0) {
                            double[] c = colour(T, v);
                            r += c[0];
                            g += c[1];
                            b += c[2];
                            a += c[3];
                        }
                    }
                }
                double n = ss * ss / strength;
                out[y * w + x] = argb(a / n, r / n, g / n, b / n);
            }
        }
        return out;
    }

    public static void main(String[] args) throws Exception {
        if (args.length >= 2 && args[0].equals("preview")) {
            preview(new File(args[1]));
            return;
        }
        File file = new File(SHEET);
        BufferedImage read = ImageIO.read(file);
        BufferedImage sheet = new BufferedImage(read.getWidth(), read.getHeight(), BufferedImage.TYPE_INT_ARGB);
        sheet.getGraphics().drawImage(read, 0, 0, null);
        for (int f = 0; f < FRAMES; f++) {
            sheet.setRGB((f % 4) * BLAZE, 512 + (f / 4) * BLAZE, BLAZE, BLAZE, blaze(BLAZE, BLAZE, f), 0, BLAZE);
        }
        for (int s = 0; s < 8; s++) {
            sheet.setRGB(s * CELL, 0, CELL, CELL, tongue(s), 0, CELL);
        }
        ImageIO.write(sheet, "png", file);
        System.out.println("painted the blaze and the tongue into " + SHEET);
    }

    /** The blaze's frames 0, 2, 4 .. and the tongue's eight stages, over black and then over a sky blue. */
    static void preview(File file) throws Exception {
        BufferedImage img = new BufferedImage(8 * BLAZE, 2 * (BLAZE + CELL * 2), BufferedImage.TYPE_INT_RGB);
        int[][] bgs = {{8, 8, 10}, {150, 185, 235}};
        for (int k = 0; k < 2; k++) {
            int oy = k * (BLAZE + CELL * 2);
            for (int i = 0; i < 8; i++) {
                lay(img, blaze(BLAZE, BLAZE, i * 2), BLAZE, BLAZE, i * BLAZE, oy, bgs[k], 1);
                lay(img, tongue(i), CELL, CELL, i * BLAZE, oy + BLAZE, bgs[k], 2);
            }
        }
        ImageIO.write(img, "png", file);
        System.out.println("wrote " + file);
    }

    /** Laid over {@code bg} as the premultiplied blend does, {@code scale} times bigger (the tongue drawn taller, too). */
    static void lay(BufferedImage img, int[] px, int w, int h, int ox, int oy, int[] bg, int scale) {
        for (int y = 0; y < h * scale; y++) {
            for (int x = 0; x < w * scale; x++) {
                int c = px[(y / scale) * w + x / scale];
                double a = (c >>> 24) / 255.0;
                int r = (int) Math.min(255, ((c >> 16) & 255) + bg[0] * (1 - a));
                int g = (int) Math.min(255, ((c >> 8) & 255) + bg[1] * (1 - a));
                int b = (int) Math.min(255, (c & 255) + bg[2] * (1 - a));
                img.setRGB(ox + x, oy + y, (r << 16) | (g << 8) | b);
            }
        }
    }

    static int argb(double a, double r, double g, double b) {
        return (to255(a) << 24) | (to255(r) << 16) | (to255(g) << 8) | to255(b);
    }

    static int to255(double v) {
        return (int) Math.round(clamp(v) * 255);
    }

    static double clamp(double v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }

    static double lerp(double k, double a, double b) {
        return a + (b - a) * k;
    }

    static double fade(double t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    static double smooth(double e0, double e1, double x) {
        double t = clamp((x - e0) / (e1 - e0));
        return t * t * (3 - 2 * t);
    }
}
