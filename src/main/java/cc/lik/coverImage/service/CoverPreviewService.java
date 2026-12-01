package cc.lik.coverImage.service;

import cc.lik.coverImage.dto.CoverGenerationRequest;
import cc.lik.coverImage.image.ImageFile;
import cc.lik.coverImage.image.ImageFormat;
import cc.lik.coverImage.image.RandomImageResponseParser.Result;
import cc.lik.coverImage.image.RandomImageSourceResolver;
import cc.lik.coverImage.image.RemoteImageClient;
import java.net.URI;
import java.util.Base64;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebInputException;
import reactor.core.publisher.Mono;
import run.halo.app.core.extension.content.Post;

@Service
@RequiredArgsConstructor
public class CoverPreviewService {
    private final AiImageGenerationService ai;
    private final RandomImageService random;
    private final RandomImageSourceResolver resolver;
    private final ArticleImages articleImages;

    public record Preview(ImageFile file, String sourceUrl) {
    }

    public Mono<Preview> generate(Post post, CoverGenerationRequest request) {
        return switch (request.getType()) {
            case "aiGenerated" -> ai.generateCandidate(post, request.getModel(), request.getSize(),
                    request.getStyle(), request.getPrompt(), request.isBackgroundOnly())
                .flatMap(file -> {
                    if (file.isUrl()) {
                        return loadLink(RemoteImageClient.httpUri(file.getUrl()));
                    }
                    if (file.isBase64()) {
                        return Mono.fromCallable(() -> decode(file.getBase64()));
                    }
                    return Mono.error(new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI 基座返回了未知的图片格式"));
                });
            case "randomImg" -> random.resolve(request.getRandomType()).flatMap(result -> switch (result) {
                case Result.File file -> Mono.just(new Preview(file.image(), null));
                case Result.Link link -> loadLink(link.uri());
            });
            default -> Mono.error(new ServerWebInputException("请选择 AI 生成或随机图"));
        };
    }

    public Mono<Preview> articleImage(Post post, String source, URI baseUrl) {
        if (!StringUtils.hasText(source)) {
            return Mono.error(new ServerWebInputException("请选择一张正文图片"));
        }
        return articleImages.list(post.getMetadata().getName()).flatMap(images -> {
            if (!images.contains(source)) {
                return Mono.error(new ServerWebInputException("请先保存包含这张图片的正文，再打开预览"));
            }
            URI uri = RemoteImageClient.httpUri(baseUrl.resolve(source).toString());
            return loadLink(uri);
        });
    }

    private Mono<Preview> loadLink(URI uri) {
        return resolver.fetchImage(new Result.Link(uri)).map(image -> new Preview(image, uri.toString()));
    }

    private Preview decode(String base64) {
        if (base64 == null || base64.length() > (RemoteImageClient.MAX_BYTES + 2L) / 3 * 4) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "图片不能超过 16 MB");
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException error) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI 基座返回的图片数据无效", error);
        }
        if (bytes.length > RemoteImageClient.MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "图片不能超过 16 MB");
        }
        var type = ImageFormat.detect(bytes);
        if (type == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI 基座返回的内容不是有效图片");
        }
        return new Preview(new ImageFile(bytes, "cover" + ImageFormat.extension(type), type), null);
    }
}
