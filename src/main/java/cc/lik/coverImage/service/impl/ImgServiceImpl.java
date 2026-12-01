package cc.lik.coverImage.service.impl;

import cc.lik.coverImage.image.TitleCoverTemplate;
import cc.lik.coverImage.service.CoverPostWriter;
import cc.lik.coverImage.service.ImageService;
import cc.lik.coverImage.service.ImageTransferService;
import cc.lik.coverImage.service.ImgService;
import cc.lik.coverImage.service.SettingConfigGetter;
import cc.lik.coverImage.service.SettingConfigGetter.CategoryCoverRule;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebInputException;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import run.halo.app.core.extension.content.Post;

@Slf4j
@Component
@RequiredArgsConstructor
public class ImgServiceImpl implements ImgService {
    private final CoverPostWriter posts;
    private final ImageService imageService;
    private final ImageTransferService transfer;
    private final SettingConfigGetter settings;
    private final TitleCoverTemplate templates;
    private final Set<String> filling = ConcurrentHashMap.newKeySet();

    @Override
    public Mono<String> fillMissingCover(String postName) {
        return Mono.defer(() -> {
            if (!filling.add(postName)) {
                return Mono.empty();
            }
            return Mono.defer(() -> posts.find(postName))
                .filter(post -> !StringUtils.hasText(post.getSpec().getCover()))
                .flatMap(this::generate)
                .flatMap(url -> posts.apply(postName, url, true))
                .doFinally(signal -> filling.remove(postName));
        });
    }

    private Mono<String> generate(Post post) {
        var categories = Optional.ofNullable(post.getSpec().getCategories()).orElseGet(List::of);
        return settings.getCategoryCoverConfig()
            .flatMap(config -> Mono.justOrEmpty(Optional.ofNullable(config.getRules()).orElseGet(List::of)
                .stream().filter(Objects::nonNull)
                .filter(rule -> StringUtils.hasText(rule.getCategory()) && categories.contains(rule.getCategory()))
                .findFirst()))
            .flatMap(rule -> fromRule(post, rule))
            .switchIfEmpty(Mono.defer(() -> fromPostSettings(post)))
            .filter(StringUtils::hasText)
            .switchIfEmpty(Mono.error(new ServerWebInputException("生成服务未返回封面图片")));
    }

    private Mono<String> fromRule(Post post, CategoryCoverRule rule) {
        return Mono.defer(() -> {
            if ("titleTemplate".equals(rule.getSource())) {
                String excerpt = Optional.ofNullable(post.getSpec().getExcerpt()).map(Post.Excerpt::getRaw)
                    .filter(StringUtils::hasText)
                    .orElseGet(() -> post.getStatus() == null ? "" : post.getStatus().getExcerpt());
                return Mono.fromCallable(() -> templates.render(post.getSpec().getTitle(), excerpt, rule.getTemplate()))
                    .subscribeOn(Schedulers.boundedElastic())
                    .flatMap(file -> transfer.updateFile(file, post));
            }
            return imageService.processFirstPostImage(post);
        }).filter(StringUtils::hasText)
            .switchIfEmpty(Mono.error(new ServerWebInputException("分类规则未生成封面图片")))
            .onErrorResume(error -> {
                if (!StringUtils.hasText(rule.getFallback())) {
                    return Mono.error(error);
                }
                log.debug("分类 {} 的封面来源失败，使用分类默认图", rule.getCategory(), error);
                return Mono.just(rule.getFallback());
            });
    }

    private Mono<String> fromPostSettings(Post post) {
        String type = Optional.ofNullable(post.getMetadata().getAnnotations())
            .map(annotations -> annotations.get("coverImgType"))
            .orElse("randomImg");
        return switch (type) {
            case "randomImg" -> imageService.processRandomImage(post);
            case "firstPostImg" -> imageService.processFirstPostImage(post);
            case "customizeImg" -> imageService.processCustomizeImage(post);
            case "aiGenerated" -> imageService.processAIGeneratedImage(post, "", "2560x1440", "默认");
            default -> Mono.error(new ServerWebInputException("未找到对应的封面来源"));
        };
    }
}
