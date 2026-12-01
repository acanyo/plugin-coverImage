package cc.lik.coverImage.image;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.LineBreakMeasurer;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.text.AttributedString;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

@Component
public class TitleCoverTemplate {
    private static final int WIDTH = 1200;
    private static final int HEIGHT = 630;
    private static final int MARGIN = 92;

    public ImageFile render(String title, String excerpt, String template) throws IOException {
        var image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        try {
            paint(graphics, title, excerpt, "centered".equals(template));
        } finally {
            graphics.dispose();
        }

        try (var bytes = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", bytes);
            return new ImageFile(bytes.toByteArray(), "cover-title-" + System.currentTimeMillis() + ".png",
                MediaType.IMAGE_PNG);
        }
    }

    private void paint(Graphics2D graphics, String title, String excerpt, boolean centered) {
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        graphics.setPaint(new GradientPaint(0, 0, color(centered ? 0xf2f7f2 : 0x0c202d),
            WIDTH, HEIGHT, color(centered ? 0xc8e6e2 : 0x215567)));
        graphics.fillRect(0, 0, WIDTH, HEIGHT);

        Font headline = Fonts.NOTO_SANS.deriveFont(Font.BOLD, 62f);
        Font subtitle = Fonts.NOTO_SANS.deriveFont(26f);
        var lines = wrap(graphics, title, headline, 3, centered);
        var details = wrap(graphics, excerpt, subtitle, 2, false);
        int blockHeight = lines.size() * 78 + (details.isEmpty() ? 0 : 18 + details.size() * 40);
        int top = (HEIGHT - blockHeight) / 2 + 26;
        graphics.setColor(color(centered ? 0x087c82 : 0x6be4dc));
        graphics.fillRoundRect(centered ? WIDTH / 2 - 29 : MARGIN, top - 47, 58, 6, 6, 6);
        drawLines(graphics, lines, top, 78, centered, color(centered ? 0x172a31 : 0xf0f9fa));
        drawLines(graphics, details, top + lines.size() * 78 + 18, 40, centered,
            color(centered ? 0x33535b : 0xaad0d6));
    }

    private List<TextLayout> wrap(Graphics2D graphics, String text, Font font, int limit,
        boolean balance) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        int maxWidth = WIDTH - 2 * MARGIN;
        String normalized = text.replaceAll("[\\p{Cntrl}\\s]+", " ").strip();
        if (normalized.isEmpty()) {
            return List.of();
        }
        var context = graphics.getFontRenderContext();
        var lines = measureLines(normalized, font, context, maxWidth, limit);
        if (balance && lines.size() > 1 && lines.getLast().getVisibleAdvance() < maxWidth * 0.4f) {
            float preferredWidth = new TextLayout(normalized, font, context).getVisibleAdvance()
                / lines.size() * 1.12f;
            if (preferredWidth < maxWidth) {
                var balanced = measureLines(normalized, font, context, preferredWidth, limit);
                if (balanced.size() == lines.size()) {
                    return balanced;
                }
            }
        }
        return lines;
    }

    private List<TextLayout> measureLines(String normalized, Font font,
        FontRenderContext context, float maxWidth, int limit) {
        var attributed = new AttributedString(normalized);
        attributed.addAttribute(TextAttribute.FONT, font);
        var measurer = new LineBreakMeasurer(attributed.getIterator(),
            BreakIterator.getLineInstance(Locale.SIMPLIFIED_CHINESE), context);
        var lines = new ArrayList<TextLayout>();
        while (measurer.getPosition() < normalized.length() && lines.size() < limit) {
            int start = measurer.getPosition();
            TextLayout line = measurer.nextLayout(maxWidth);
            int end = measurer.getPosition();
            if (lines.size() == limit - 1 && end < normalized.length()) {
                var characters = BreakIterator.getCharacterInstance(Locale.ROOT);
                characters.setText(normalized);
                do {
                    line = new TextLayout(normalized.substring(start, end).stripTrailing() + "…", font, context);
                    end = characters.preceding(end);
                } while (line.getAdvance() > maxWidth && end >= start);
            }
            lines.add(line);
        }
        return lines;
    }

    private void drawLines(Graphics2D graphics, List<TextLayout> lines, int top, int lineHeight,
        boolean centered, Color foreground) {
        graphics.setColor(foreground);
        for (TextLayout line : lines) {
            float x = centered ? (WIDTH - line.getVisibleAdvance()) / 2 : MARGIN;
            line.draw(graphics, x, top + line.getAscent());
            top += lineHeight;
        }
    }

    private Color color(int rgb) {
        return new Color(rgb);
    }

    private static class Fonts {
        private static final Font NOTO_SANS = load();

        private static Font load() {
            var resource = new ClassPathResource("fonts/noto-sans-sc/NotoSansSC-Regular.otf",
                TitleCoverTemplate.class.getClassLoader());
            try (var stream = resource.getInputStream()) {
                return Font.createFont(Font.TRUETYPE_FONT, stream);
            } catch (IOException | FontFormatException error) {
                throw new IllegalStateException("无法加载标题模板字体", error);
            }
        }
    }
}
