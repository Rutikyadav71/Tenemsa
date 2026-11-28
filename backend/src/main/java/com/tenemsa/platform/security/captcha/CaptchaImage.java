package com.tenemsa.platform.security.captcha;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Map;
import java.util.Random;

/**
 * Draws the "type the characters" picture. The characters are drawn as strokes from the table below, not with a
 * font, so it works in a slim container that has no fonts installed. Each character gets its own rotation, size
 * and wobble, lines cross the whole picture and the result is bent sideways, which makes cutting it into single
 * characters harder for simple programs. It is one layer of several (see CaptchaService), not the only defence.
 */
final class CaptchaImage {
    private CaptchaImage() {}

    static final int WIDTH = 240;
    static final int HEIGHT = 80;

    /** Characters that cannot be mistaken for each other. Every one is a few strokes on a 4 x 6 grid. */
    static final String ALPHABET = "ACDEFHJKMNPRTUWXY478";

    private static final Map<Character, double[][]> GLYPHS = Map.ofEntries(
            Map.entry('A', new double[][]{{0, 6, 2, 0, 4, 6}, {1, 4, 3, 4}}),
            Map.entry('C', new double[][]{{4, 1, 3, 0, 1, 0, 0, 1, 0, 5, 1, 6, 3, 6, 4, 5}}),
            Map.entry('D', new double[][]{{0, 0, 0, 6}, {0, 0, 2, 0, 4, 2, 4, 4, 2, 6, 0, 6}}),
            Map.entry('E', new double[][]{{4, 0, 0, 0, 0, 6, 4, 6}, {0, 3, 3, 3}}),
            Map.entry('F', new double[][]{{4, 0, 0, 0, 0, 6}, {0, 3, 3, 3}}),
            Map.entry('H', new double[][]{{0, 0, 0, 6}, {4, 0, 4, 6}, {0, 3, 4, 3}}),
            Map.entry('J', new double[][]{{4, 0, 4, 5, 3, 6, 1, 6, 0, 5}}),
            Map.entry('K', new double[][]{{0, 0, 0, 6}, {4, 0, 0, 3, 4, 6}}),
            Map.entry('M', new double[][]{{0, 6, 0, 0, 2, 3, 4, 0, 4, 6}}),
            Map.entry('N', new double[][]{{0, 6, 0, 0, 4, 6, 4, 0}}),
            Map.entry('P', new double[][]{{0, 6, 0, 0, 3, 0, 4, 1, 4, 2, 3, 3, 0, 3}}),
            Map.entry('R', new double[][]{{0, 6, 0, 0, 3, 0, 4, 1, 4, 2, 3, 3, 0, 3}, {2, 3, 4, 6}}),
            Map.entry('T', new double[][]{{0, 0, 4, 0}, {2, 0, 2, 6}}),
            Map.entry('U', new double[][]{{0, 0, 0, 5, 1, 6, 3, 6, 4, 5, 4, 0}}),
            Map.entry('W', new double[][]{{0, 0, 1, 6, 2, 2, 3, 6, 4, 0}}),
            Map.entry('X', new double[][]{{0, 0, 4, 6}, {4, 0, 0, 6}}),
            Map.entry('Y', new double[][]{{0, 0, 2, 3, 4, 0}, {2, 3, 2, 6}}),
            Map.entry('4', new double[][]{{3, 6, 3, 0, 0, 4, 4, 4}}),
            Map.entry('7', new double[][]{{0, 0, 4, 0, 1, 6}}),
            Map.entry('8', new double[][]{{1, 0, 3, 0, 4, 1, 4, 2, 3, 3, 1, 3, 0, 2, 0, 1, 1, 0},
                    {1, 3, 0, 4, 0, 5, 1, 6, 3, 6, 4, 5, 4, 4, 3, 3}}));

    static byte[] render(String text, Random rnd) throws IOException {
        BufferedImage img = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        var g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setColor(new Color(246, 247, 251));
        g.fillRect(0, 0, WIDTH, HEIGHT);

        // Background scribbles first, so they sit behind and between the characters.
        for (int i = 0; i < 5; i++) {
            g.setColor(new Color(170 + rnd.nextInt(50), 170 + rnd.nextInt(50), 190 + rnd.nextInt(50)));
            g.setStroke(new BasicStroke(1.2f + rnd.nextFloat() * 1.5f));
            Path2D p = new Path2D.Double();
            p.moveTo(rnd.nextInt(30), rnd.nextInt(HEIGHT));
            p.curveTo(60 + rnd.nextInt(40), rnd.nextInt(HEIGHT), 120 + rnd.nextInt(40), rnd.nextInt(HEIGHT), WIDTH - rnd.nextInt(30), rnd.nextInt(HEIGHT));
            g.draw(p);
        }

        int n = text.length();
        double slot = (WIDTH - 20.0) / n;
        for (int i = 0; i < n; i++) {
            double[][] strokes = GLYPHS.get(text.charAt(i));
            if (strokes == null) continue;
            double scale = 5.2 + rnd.nextDouble() * 1.2;           // pixels per grid unit
            double cx = 10 + slot * i + slot / 2 + (rnd.nextDouble() - 0.5) * 6;
            double cy = HEIGHT / 2.0 + (rnd.nextDouble() - 0.5) * 10;
            double angle = Math.toRadians((rnd.nextDouble() - 0.5) * 34);
            AffineTransform at = new AffineTransform();
            at.translate(cx, cy);
            at.rotate(angle);
            at.scale(scale, scale);
            at.translate(-2, -3);                                   // centre of the 4 x 6 grid
            g.setColor(new Color(20 + rnd.nextInt(70), 20 + rnd.nextInt(60), 60 + rnd.nextInt(100)));
            g.setStroke(new BasicStroke(3.0f + rnd.nextFloat() * 1.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (double[] s : strokes) {
                Path2D p = new Path2D.Double();
                for (int k = 0; k + 1 < s.length; k += 2) {
                    double x = s[k] + (rnd.nextDouble() - 0.5) * 0.35;
                    double y = s[k + 1] + (rnd.nextDouble() - 0.5) * 0.35;
                    if (k == 0) p.moveTo(x, y); else p.lineTo(x, y);
                }
                g.draw(at.createTransformedShape(p));
            }
        }

        // Lines through the characters, the same weight as the strokes.
        for (int i = 0; i < 3; i++) {
            g.setColor(new Color(110 + rnd.nextInt(60), 110 + rnd.nextInt(60), 150 + rnd.nextInt(60), 190));
            g.setStroke(new BasicStroke(2.2f));
            Path2D p = new Path2D.Double();
            p.moveTo(0, 10 + rnd.nextInt(HEIGHT - 20));
            p.curveTo(70, rnd.nextInt(HEIGHT), 150, rnd.nextInt(HEIGHT), WIDTH, 10 + rnd.nextInt(HEIGHT - 20));
            g.draw(p);
        }
        for (int i = 0; i < 90; i++) {
            g.setColor(new Color(60 + rnd.nextInt(150), 60 + rnd.nextInt(150), 100 + rnd.nextInt(150)));
            g.fillOval(rnd.nextInt(WIDTH), rnd.nextInt(HEIGHT), 2, 2);
        }
        g.dispose();

        BufferedImage bent = wave(img, rnd);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(bent, "png", out);
        return out.toByteArray();
    }

    /** Shifts each column up or down along a sine wave so straight edges become curves. */
    private static BufferedImage wave(BufferedImage src, Random rnd) {
        BufferedImage out = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        double amp = 3.0 + rnd.nextDouble() * 2.0;
        double period = 60 + rnd.nextDouble() * 40;
        double phase = rnd.nextDouble() * Math.PI * 2;
        int bg = new Color(246, 247, 251).getRGB();
        for (int x = 0; x < WIDTH; x++) {
            int shift = (int) Math.round(Math.sin(x / period * Math.PI * 2 + phase) * amp);
            for (int y = 0; y < HEIGHT; y++) {
                int sy = y - shift;
                out.setRGB(x, y, sy >= 0 && sy < HEIGHT ? src.getRGB(x, sy) : bg);
            }
        }
        return out;
    }
}
