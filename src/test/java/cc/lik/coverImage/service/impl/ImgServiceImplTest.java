package cc.lik.coverImage.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cc.lik.coverImage.image.TitleCoverTemplate;
import cc.lik.coverImage.service.CoverPostWriter;
import cc.lik.coverImage.service.ImageService;
import cc.lik.coverImage.service.ImageTransferService;
import cc.lik.coverImage.service.SettingConfigGetter;
import cc.lik.coverImage.service.SettingConfigGetter.CategoryCoverConfig;
import cc.lik.coverImage.service.SettingConfigGetter.CategoryCoverRule;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.web.server.ServerWebInputException;
import reactor.core.publisher.Mono;
import run.halo.app.core.extension.content.Post;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;

class ImgServiceImplTest {
    private final CoverPostWriter posts = mock(CoverPostWriter.class);
    private final ImageService images = mock(ImageService.class);
    private final SettingConfigGetter settings = mock(SettingConfigGetter.class);
    private final ImgServiceImpl service = new ImgServiceImpl(posts, images, mock(ImageTransferService.class),
        settings, new TitleCoverTemplate());

    @Test
    void usesTheFirstMatchingCategoryAndFallsBackWhenTheArticleHasNoImages() {
        var post = post(null);
        post.getSpec().setCategories(List.of("tech", "travel"));
        var config = new CategoryCoverConfig();
        config.setRules(List.of(rule("travel", "/upload/travel.png"), rule("tech", "/upload/tech.png")));
        when(posts.find("post")).thenReturn(Mono.just(post));
        when(settings.getCategoryCoverConfig()).thenReturn(Mono.just(config));
        when(images.processFirstPostImage(post)).thenReturn(Mono.error(new ServerWebInputException("未找到正文图片")));
        when(posts.apply("post", "/upload/travel.png", true)).thenReturn(Mono.just("/upload/travel.png"));

        assertEquals("/upload/travel.png", service.fillMissingCover("post").block(Duration.ofSeconds(2)));
        verify(posts).apply("post", "/upload/travel.png", true);
    }

    @Test
    void anExistingCoverSkipsGenerationEntirely() {
        when(posts.find("post")).thenReturn(Mono.just(post("/upload/existing.png")));

        assertNull(service.fillMissingCover("post").block(Duration.ofSeconds(2)));
        verifyNoInteractions(images, settings);
    }

    @Test
    void aManualCoverAddedWhileFillingWinsAfterAVersionConflict() {
        var client = mock(ReactiveExtensionClient.class);
        var blank = post(null);
        var edited = post("/upload/manual.png");
        when(client.fetch(Post.class, "post")).thenReturn(Mono.just(blank)).thenReturn(Mono.just(edited));
        when(client.update(any(Post.class))).thenReturn(Mono.error(new OptimisticLockingFailureException("conflict")));

        assertNull(new CoverPostWriter(client).apply("post", "/upload/generated.png", true).block(Duration.ofSeconds(2)));
        assertEquals("/upload/manual.png", edited.getSpec().getCover());
        verify(client).update(blank);
    }

    private CategoryCoverRule rule(String category, String fallback) {
        var rule = new CategoryCoverRule();
        rule.setCategory(category);
        rule.setFallback(fallback);
        return rule;
    }

    private Post post(String cover) {
        var post = new Post();
        post.setMetadata(new Metadata());
        post.getMetadata().setName("post");
        post.setSpec(new Post.PostSpec());
        post.getSpec().setCover(cover);
        return post;
    }
}
