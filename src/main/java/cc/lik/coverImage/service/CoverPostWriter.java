package cc.lik.coverImage.service;

import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;
import run.halo.app.core.extension.content.Post;
import run.halo.app.extension.ReactiveExtensionClient;

@Component
@RequiredArgsConstructor
public class CoverPostWriter {
    private final ReactiveExtensionClient client;

    public Mono<Post> find(String postName) {
        return client.fetch(Post.class, postName)
            .filter(post -> !post.isDeleted())
            .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "文章不存在")));
    }

    public Mono<String> apply(String postName, String imageUrl, boolean onlyIfMissing) {
        return Mono.defer(() -> find(postName).flatMap(post -> {
            if (onlyIfMissing && StringUtils.hasText(post.getSpec().getCover())) {
                return Mono.empty();
            }
            post.getSpec().setCover(imageUrl);
            return client.update(post).thenReturn(imageUrl);
        })).retryWhen(Retry.backoff(3, Duration.ofMillis(100))
            .filter(OptimisticLockingFailureException.class::isInstance)
            .onRetryExhaustedThrow((spec, signal) -> signal.failure()));
    }
}
