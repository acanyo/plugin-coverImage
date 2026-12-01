package cc.lik.coverImage.service.impl;

import cc.lik.coverImage.service.SettingConfigGetter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import run.halo.app.plugin.ReactiveSettingFetcher;

@Component
@RequiredArgsConstructor
public class SettingConfigGetterImpl implements SettingConfigGetter {
    private final ReactiveSettingFetcher settingFetcher;

    @Override
    public Mono<BasicConfig> getBasicConfig() {
       return settingFetcher.fetch(BasicConfig.GROUP, BasicConfig.class)
           .defaultIfEmpty(new BasicConfig());
    }

    @Override
    public Mono<AIConfig> getAIConfig() {
        return settingFetcher.fetch(AIConfig.GROUP, AIConfig.class)
            .defaultIfEmpty(new AIConfig());
    }

    @Override
    public Mono<ImageProcessingConfig> getImageProcessingConfig() {
        return settingFetcher.fetch(ImageProcessingConfig.GROUP, ImageProcessingConfig.class)
            .defaultIfEmpty(new ImageProcessingConfig());
    }

    @Override
    public Mono<RandomImageConfig> getRandomImageConfig() {
        return settingFetcher.fetch(RandomImageConfig.GROUP, RandomImageConfig.class)
            .defaultIfEmpty(new RandomImageConfig());
    }

    @Override
    public Mono<CategoryCoverConfig> getCategoryCoverConfig() {
        return settingFetcher.fetch(CategoryCoverConfig.GROUP, CategoryCoverConfig.class)
            .defaultIfEmpty(new CategoryCoverConfig());
    }
}
