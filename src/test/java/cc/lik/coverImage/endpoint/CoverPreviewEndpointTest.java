package cc.lik.coverImage.endpoint;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cc.lik.coverImage.image.ImageFile;
import cc.lik.coverImage.service.CoverPostWriter;
import cc.lik.coverImage.service.CoverPreviewService;
import cc.lik.coverImage.service.ImageTransferService;
import cc.lik.coverImage.service.SettingConfigGetter;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import run.halo.app.core.extension.content.Post;
import run.halo.app.infra.ExternalUrlSupplier;

class CoverPreviewEndpointTest {
    @Test
    void previewsWithoutUploadingOrChangingCover() {
        var previews = mock(CoverPreviewService.class);
        var posts = mock(CoverPostWriter.class);
        var transfer = mock(ImageTransferService.class);
        var post = new Post();
        var bytes = Base64.getDecoder().decode("R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7");
        var image = new ImageFile(bytes, "cover.gif", MediaType.IMAGE_GIF);
        when(posts.find("post")).thenReturn(Mono.just(post));
        when(previews.generate(eq(post), any()))
            .thenReturn(Mono.just(new CoverPreviewService.Preview(image, "https://example.com/cover.gif")));

        var client = WebTestClient.bindToRouterFunction(new CoverPreviewEndpoint(previews, posts, transfer,
            mock(SettingConfigGetter.class), mock(ExternalUrlSupplier.class)).endpoint()).build();
        client.post().uri("/previews/post/generate")
            .bodyValue(Map.of("type", "aiGenerated", "backgroundOnly", true))
            .exchange().expectStatus().isOk()
            .expectHeader().contentType(MediaType.APPLICATION_OCTET_STREAM)
            .expectHeader().valueEquals("X-Cover-Media-Type", "image/gif")
            .expectBody(byte[].class).isEqualTo(bytes);

        verify(posts, never()).apply(any(), any(), eq(false));
        verifyNoInteractions(transfer);
    }
}
