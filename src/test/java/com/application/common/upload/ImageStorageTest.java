package com.application.common.upload;

import com.application.common.exception.custom.CustomApiException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ImageStorageTest {

    @TempDir Path dir;

    private ImageStorage storage() {
        return new ImageStorage(dir.toString(), "https://onz.test/uploads/", 10_000_000);
    }

    private static byte[] jpeg(int w, int h) throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB), "jpg", out);
        return out.toByteArray();
    }

    @Test
    @DisplayName("큰 JPEG 는 긴 변 1600px 로 줄여 저장하고 공개 URL 을 돌려준다")
    void downscalesLargeJpeg() throws Exception {
        String url = storage().store(jpeg(4000, 3000), "bars");

        assertThat(url).startsWith("https://onz.test/uploads/bars/").endsWith(".jpg");
        Path saved = dir.resolve(url.substring("https://onz.test/uploads/".length()));
        BufferedImage img = ImageIO.read(Files.newInputStream(saved));
        assertThat(Math.max(img.getWidth(), img.getHeight())).isEqualTo(ImageStorage.MAX_EDGE);
        assertThat(storage().isOwnUrl(url)).isTrue();
    }

    @Test
    @DisplayName("작은 이미지는 그대로 저장한다")
    void keepsSmallImage() throws Exception {
        byte[] small = jpeg(800, 600);
        String url = storage().store(small, "drinks");
        Path saved = dir.resolve(url.substring("https://onz.test/uploads/".length()));
        assertThat(Files.readAllBytes(saved)).isEqualTo(small);
    }

    @Test
    @DisplayName("이미지가 아닌 파일은 확장자와 상관없이 거절한다")
    void rejectsNonImage() {
        assertThatThrownBy(() -> storage().store("<html>".getBytes(), "misc"))
                .isInstanceOf(CustomApiException.class);
    }

    @Test
    @DisplayName("외부 URL 은 우리 사진이 아니다")
    void foreignUrlIsNotOwn() {
        assertThat(storage().isOwnUrl("https://onz.test/uploadsX/a.jpg")).isFalse();
        assertThat(storage().isOwnUrl("https://evil.example/uploads/a.jpg")).isFalse();
    }
}
