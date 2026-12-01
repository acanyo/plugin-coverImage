package cc.lik.coverImage.endpoint;

import static org.springdoc.core.fn.builders.apiresponse.Builder.responseBuilder;
import static org.springdoc.core.fn.builders.parameter.Builder.parameterBuilder;

import cc.lik.coverImage.dto.CoverGenerationResponse;
import cc.lik.coverImage.service.ImgService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springdoc.webflux.core.fn.SpringdocRouteBuilder;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import org.springframework.web.server.ServerWebInputException;
import reactor.core.publisher.Mono;
import run.halo.app.core.extension.content.Post;
import run.halo.app.core.extension.endpoint.CustomEndpoint;
import run.halo.app.extension.GroupVersion;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.ReactiveExtensionClient;
import run.halo.app.extension.index.query.Queries;

@Component
@RequiredArgsConstructor
public class CoverManagementEndpoint implements CustomEndpoint {
    private static final int PAGE_SIZE = 20;
    private final ReactiveExtensionClient client;
    private final ImgService images;

    record MissingPost(String name, String title) {
    }

    record MissingPostPage(List<MissingPost> items, boolean hasNext) {
    }

    @Override
    public GroupVersion groupVersion() {
        return GroupVersion.parseAPIVersion("coverimage.lik.cc/v1alpha1");
    }

    @Override
    public RouterFunction<ServerResponse> endpoint() {
        var tag = "coverimage.lik.cc/v1alpha1/CoverManagement";
        return SpringdocRouteBuilder.route()
            .GET("missing-covers", this::list, builder -> builder
                .operationId("ListMissingCovers").tag(tag)
                .parameter(parameterBuilder().name("category").description("分类名称"))
                .parameter(parameterBuilder().name("page").description("页码").implementation(Integer.class))
                .response(responseBuilder().implementation(MissingPostPage.class)))
            .PUT("missing-covers/{postName}", this::fill, builder -> builder
                .operationId("FillMissingCover").tag(tag)
                .parameter(parameterBuilder().name("postName").description("文章名称"))
                .response(responseBuilder().implementation(CoverGenerationResponse.class)))
            .build();
    }

    private Mono<ServerResponse> list(ServerRequest request) {
        int page = page(request);
        String category = request.queryParam("category").orElse("");
        var sort = Sort.by(Sort.Order.desc("metadata.creationTimestamp"), Sort.Order.asc("metadata.name"));
        var options = ListOptions.builder().andQuery(Queries.equal("spec.deleted", false));
        if (StringUtils.hasText(category)) {
            options.andQuery(Queries.equal("spec.categories", category));
        }
        return client.listAll(Post.class, options.build(), sort)
            .filter(post -> !post.isDeleted() && !StringUtils.hasText(post.getSpec().getCover()))
            .skip((page - 1L) * PAGE_SIZE)
            .take(PAGE_SIZE + 1)
            .map(post -> new MissingPost(post.getMetadata().getName(), post.getSpec().getTitle()))
            .collectList()
            .flatMap(items -> ServerResponse.ok().bodyValue(new MissingPostPage(
                items.subList(0, Math.min(items.size(), PAGE_SIZE)), items.size() > PAGE_SIZE)));
    }

    private Mono<ServerResponse> fill(ServerRequest request) {
        return images.fillMissingCover(request.pathVariable("postName"))
            .map(url -> CoverGenerationResponse.builder().status("success").imageUrl(url).build())
            .defaultIfEmpty(CoverGenerationResponse.builder().status("skipped")
                .message("已有封面或正在补齐").build())
            .flatMap(result -> ServerResponse.ok().bodyValue(result));
    }

    private int page(ServerRequest request) {
        try {
            int page = Integer.parseInt(request.queryParam("page").orElse("1"));
            if (page < 1) {
                throw new NumberFormatException();
            }
            return page;
        } catch (NumberFormatException error) {
            throw new ServerWebInputException("页码必须是正整数");
        }
    }
}
