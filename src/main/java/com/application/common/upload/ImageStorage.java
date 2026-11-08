package com.application.common.upload;

import com.application.common.exception.custom.CustomApiException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/**
 * 사진을 서버 디스크에 저장하고 공개 URL 을 돌려준다.
 *
 * <p>S3 는 2026-05 에 끊었고 이미지는 EC2 디스크(/var/onz/uploads)에서 nginx 가 서빙한다.
 * 그래서 업로드도 같은 폴더에 쓴다. 파일 내용(매직 바이트)으로 형식을 판정하고 확장자·Content-Type 은 믿지 않는다.</p>
 *
 * <p>JPEG/PNG 는 긴 변이 {@value #MAX_EDGE}px 을 넘으면 줄여서 다시 저장한다(휴대폰 원본 4~8MB → 수백 KB).
 * WebP 는 JDK 가 읽지 못해 그대로 저장한다.</p>
 */
@Slf4j
@Component
public class ImageStorage {

    static final int MAX_EDGE = 1600;
    private static final Set<String> SUBDIRS = Set.of("bars", "articles", "drinks", "misc");

    private final Path root;
    private final String publicBaseUrl;
    private final long maxBytes;

    public ImageStorage(@Value("${onz.upload.dir:./uploads}") String dir,
                        @Value("${onz.upload.public-base-url:http://localhost:8080/onz/uploads}") String publicBaseUrl,
                        @Value("${onz.upload.max-bytes:10485760}") long maxBytes) {
        this.root = Path.of(dir).toAbsolutePath().normalize();
        this.publicBaseUrl = publicBaseUrl.endsWith("/") ? publicBaseUrl.substring(0, publicBaseUrl.length() - 1) : publicBaseUrl;
        this.maxBytes = maxBytes;
    }

    public Path root() {
        return root;
    }

    /** 이 서버가 저장한 사진의 URL 인가. 앱이 보낸 photoUrl 이 임의 외부 주소가 아닌지 확인할 때 쓴다. */
    public boolean isOwnUrl(String url) {
        return url != null && url.startsWith(publicBaseUrl + "/");
    }

    /**
     * @param subdir bars | articles | drinks | misc
     * @return 공개 URL
     */
    public String store(MultipartFile file, String subdir) {
        if (!SUBDIRS.contains(subdir)) {
            throw new IllegalArgumentException("unknown upload subdir: " + subdir);
        }
        if (file == null || file.isEmpty()) {
            throw new CustomApiException("사진 파일이 비어 있어요");
        }
        if (file.getSize() > maxBytes) {
            throw new CustomApiException("사진은 " + (maxBytes / 1024 / 1024) + "MB 까지 올릴 수 있어요");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new CustomApiException("사진을 읽지 못했어요");
        }
        return store(bytes, subdir);
    }

    String store(byte[] bytes, String subdir) {
        Format format = Format.detect(bytes);
        if (format == null) {
            throw new CustomApiException("JPG, PNG, WebP 사진만 올릴 수 있어요");
        }

        byte[] out = bytes;
        String ext = format.ext;
        if (format != Format.WEBP) {
            Resized r = downscale(bytes, format);
            if (r != null) {
                out = r.bytes;
                ext = r.ext;
            }
        }

        LocalDate today = LocalDate.now();
        String relative = String.format("%s/%d/%02d/%s.%s", subdir, today.getYear(), today.getMonthValue(),
                UUID.randomUUID().toString().replace("-", ""), ext);
        Path target = root.resolve(relative).normalize();
        if (!target.startsWith(root)) {
            throw new IllegalStateException("path escape");
        }
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, out);
        } catch (IOException e) {
            log.error("[upload] 저장 실패 {}", target, e);
            throw new CustomApiException("사진을 저장하지 못했어요. 잠시 후 다시 시도해 주세요");
        }
        return publicBaseUrl + "/" + relative;
    }

    private record Resized(byte[] bytes, String ext) {}

    /** 긴 변이 MAX_EDGE 이하이면 null(원본 유지). 읽을 수 없는 이미지도 null — 형식은 이미 검증됐다. */
    private static Resized downscale(byte[] bytes, Format format) {
        try {
            BufferedImage src = ImageIO.read(new ByteArrayInputStream(bytes));
            if (src == null) return null;
            int w = src.getWidth(), h = src.getHeight();
            int edge = Math.max(w, h);
            if (edge <= MAX_EDGE) return null;

            double scale = (double) MAX_EDGE / edge;
            int nw = Math.max(1, (int) Math.round(w * scale));
            int nh = Math.max(1, (int) Math.round(h * scale));
            boolean alpha = format == Format.PNG && src.getColorModel().hasAlpha();
            BufferedImage dst = new BufferedImage(nw, nh, alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
            Graphics2D g = dst.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(src, 0, 0, nw, nh, null);
            g.dispose();

            var buf = new java.io.ByteArrayOutputStream();
            if (alpha) {
                ImageIO.write(dst, "png", buf);
                return new Resized(buf.toByteArray(), "png");
            }
            writeJpeg(dst, buf, 0.85f);
            return new Resized(buf.toByteArray(), "jpg");
        } catch (IOException | RuntimeException e) {
            log.warn("[upload] 축소 실패, 원본 저장: {}", e.toString());
            return null;
        }
    }

    private static void writeJpeg(BufferedImage img, OutputStream out, float quality) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(quality);
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(ios);
            writer.write(null, new IIOImage(img, null, null), param);
        } finally {
            writer.dispose();
        }
    }

    enum Format {
        JPEG("jpg"), PNG("png"), WEBP("webp");

        final String ext;

        Format(String ext) {
            this.ext = ext;
        }

        static Format detect(byte[] b) {
            if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) return JPEG;
            if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return PNG;
            if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                    && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return WEBP;
            return null;
        }
    }
}
