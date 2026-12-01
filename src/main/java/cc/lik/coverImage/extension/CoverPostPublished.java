package cc.lik.coverImage.extension;

import cc.lik.coverImage.service.ImgService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import run.halo.app.event.post.PostPublishedEvent;

@Slf4j
@Component
@RequiredArgsConstructor
public class CoverPostPublished {
    private final ImgService images;

    @EventListener(PostPublishedEvent.class)
    public void onPostPublished(PostPublishedEvent event) {
        images.fillMissingCover(event.getName()).subscribe(
            url -> log.info("已补齐文章 {} 的封面", event.getName()),
            error -> log.warn("补齐文章 {} 的封面失败", event.getName(), error));
    }
}
