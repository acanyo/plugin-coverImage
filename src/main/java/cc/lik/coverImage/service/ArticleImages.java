package cc.lik.coverImage.service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.jsoup.Jsoup;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Mono;
import run.halo.app.content.ContentWrapper;
import run.halo.app.content.PostContentService;

@Component
@RequiredArgsConstructor
public class ArticleImages {
    private static final Pattern MARKDOWN_IMAGE = Pattern.compile("!\\[[^\\]]*]\\(\\s*(?:<([^>]+)>|([^\\s)]+))");

    private final PostContentService contentService;

    public Mono<List<String>> list(String postName) {
        return contentService.getHeadContent(postName)
            .switchIfEmpty(Mono.defer(() -> contentService.getReleaseContent(postName)))
            .map(this::extract)
            .defaultIfEmpty(List.of());
    }

    private List<String> extract(ContentWrapper content) {
        var sources = new LinkedHashSet<String>();
        collectHtml(content.getContent(), sources);
        if (sources.isEmpty() && "markdown".equals(content.getRawType()) && content.getRaw() != null) {
            var images = MARKDOWN_IMAGE.matcher(content.getRaw());
            while (images.find()) {
                sources.add(images.group(1) != null ? images.group(1) : images.group(2));
            }
        }
        if (sources.isEmpty()) {
            collectHtml(content.getRaw(), sources);
        }
        return List.copyOf(sources);
    }

    private void collectHtml(String html, LinkedHashSet<String> sources) {
        if (StringUtils.hasText(html)) {
            Jsoup.parse(html).select("img[src]").stream()
                .map(image -> image.attr("src").strip())
                .filter(StringUtils::hasText)
                .forEach(sources::add);
        }
    }
}
