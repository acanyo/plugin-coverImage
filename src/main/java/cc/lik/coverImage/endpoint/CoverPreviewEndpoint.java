package cc.lik.coverImage.endpoint;

import static org.springdoc.core.fn.builders.apiresponse.Builder.responseBuilder;
import static org.springdoc.core.fn.builders.parameter.Builder.parameterBuilder;
import static org.springdoc.core.fn.builders.requestbody.Builder.requestBodyBuilder;

import cc.lik.coverImage.dto.CoverGenerationRequest;
import cc.lik.coverImage.dto.CoverGenerationResponse;
import cc.lik.coverImage.image.RemoteImageClient;
import cc.lik.coverImage.service.CoverPostWriter;
import cc.lik.coverImage.service.CoverPreviewService;
import cc.lik.coverImage.service.ImageTransferService;
import cc.lik.coverImage.service.SettingConfigGetter;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.springdoc.webflux.core.fn.SpringdocRouteBuilder;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.BodyExtractors;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebInputException;
import org.springframework.web.util.UriUtils;
import reactor.core.publisher.Mono;
import run.halo.app.core.extension.endpoint.CustomEndpoint;
import run.halo.app.extension.GroupVersion;
import run.halo.app.infra.ExternalUrlSupplier;

@Component
@RequiredArgsConstructor
public class CoverPreviewEndpoint implements CustomEndpoint {
    private final CoverPreviewService previews;
    private final CoverPostWriter posts;
    private final ImageTransferService transfer;
    private final SettingConfigGetter settings;
    private final ExternalUrlSupplier externalUrl;

    record ArticleImageRequest(String source) {
    }

    @Override
    public GroupVersion groupVersion() {
        return GroupVersion.parseAPIVersion("coverimage.lik.cc/v1alpha1");
    }

    @Override
    public RouterFunction<ServerResponse> endpoint() {
        var tag = "coverimage.lik.cc/v1alpha1/CoverPreview";
        return SpringdocRouteBuilder.route()
            .POST("previews/{postName}/generate", this::generate, builder -> builder
                .operationId("GenerateCoverPreview").tag(tag)
                .parameter(parameterBuilder().name("postName").description("文章名称"))
                .requestBody(requestBodyBuilder().implementation(CoverGenerationRequest.class))
                .response(responseBuilder().implementation(byte[].class)))
            .POST("previews/{postName}/article-image", this::articleImage, builder -> builder
                .operationId("PreviewArticleImage").tag(tag)
                .parameter(parameterBuilder().name("postName").description("文章名称"))
                .requestBody(requestBodyBuilder().implementation(ArticleImageRequest.class))
                .response(responseBuilder().implementation(byte[].class)))
            .PUT("covers/{postName}", this::apply, builder -> builder
                .operationId("ApplyCover").tag(tag)
                .parameter(parameterBuilder().name("postName").description("文章名称"))
                .requestBody(requestBodyBuilder().implementation(byte[].class))
                .response(responseBuilder().implementation(CoverGenerationResponse.class)))
            .build();
    }

    private Mono<ServerResponse> generate(ServerRequest request) {
        return request.bodyToMono(CoverGenerationRequest.class)
            .switchIfEmpty(Mono.error(new ServerWebInputException("请选择封面生成方式")))
            .flatMap(CoverImageEndpoint::validateRequest)
            .flatMap(options -> posts.find(request.pathVariable("postName"))
                .flatMap(post -> previews.generate(post, options)))
            .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.BAD_GATEWAY, "生成服务未返回图片")))
            .flatMap(this::previewResponse);
    }

    private Mono<ServerResponse> articleImage(ServerRequest request) {
        return request.bodyToMono(ArticleImageRequest.class)
            .switchIfEmpty(Mono.error(new ServerWebInputException("请选择一张正文图片")))
            .flatMap(image -> posts.find(request.pathVariable("postName"))
                .flatMap(post -> previews.articleImage(post, image.source(),
                    URI.create(externalUrl.getURL(request.exchange().getRequest()).toString()))))
            .flatMap(this::previewResponse);
    }

    private Mono<ServerResponse> previewResponse(CoverPreviewService.Preview preview) {
        var response = ServerResponse.ok()
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.APPLICATION_OCTET_STREAM)
            .contentLength(preview.file().bytes().length)
            .header("X-Content-Type-Options", "nosniff")
            .header("X-Cover-Media-Type", preview.file().mediaType().toString());
        if (preview.sourceUrl() != null) {
            response.header("X-Cover-Source", UriUtils.encode(preview.sourceUrl(), StandardCharsets.UTF_8));
        }
        return response.bodyValue(preview.file().bytes());
    }

    private Mono<ServerResponse> apply(ServerRequest request) {
        String postName = request.pathVariable("postName");
        String source = request.queryParam("source").orElse("");
        boolean articleImage = request.queryParam("articleImage").filter("true"::equals).isPresent();
        var body = request.body(BodyExtractors.toDataBuffers());
        return Mono.zip(posts.find(postName), settings.getBasicConfig(), settings.getImageProcessingConfig())
            .flatMap(tuple -> {
                boolean reference = StringUtils.hasText(source) && !tuple.getT3().isEnabled()
                    && (articleImage || !StringUtils.hasText(tuple.getT2().getFilePolicy()));
                if (reference) {
                    String url = validateReference(source);
                    return body.doOnNext(DataBufferUtils::release).then(Mono.just(url));
                }
                return transfer.updateFile(body, tuple.getT1(), "cover-" + System.currentTimeMillis(),
                    request.headers().contentType().orElse(MediaType.APPLICATION_OCTET_STREAM));
            })
            .flatMap(url -> posts.apply(postName, url, false))
            .flatMap(url -> ServerResponse.ok().bodyValue(CoverGenerationResponse.builder()
                .status("success").imageUrl(url).build()));
    }

    private String validateReference(String source) {
        if (source.startsWith("/") && !source.startsWith("//")) {
            try {
                return URI.create(source).toString();
            } catch (IllegalArgumentException error) {
                throw new ServerWebInputException("图片地址无效", null, error);
            }
        }
        return RemoteImageClient.httpUri(source).toString();
    }
}
