package cc.lik.coverImage.service;

import reactor.core.publisher.Mono;

public interface ImgService {
    Mono<String> fillMissingCover(String postName);
}
