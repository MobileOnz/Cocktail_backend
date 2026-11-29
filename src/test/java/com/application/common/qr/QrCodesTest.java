package com.application.common.qr;

import com.application.domain.bar.support.BarShareLinks;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class QrCodesTest {

    private final BarShareLinks links = new BarShareLinks("https://onz-cocktail.kr/onz/");

    @Test
    void 매장_QR_링크는_앱이_원시_페이로드로_되돌릴_수_있는_모양이다() {
        String url = links.forScan("jeongryujang.3.abc_DEF-123");
        assertThat(url).isEqualTo("https://onz-cocktail.kr/onz/v/jeongryujang?k=3&s=abc_DEF-123");
        assertThatThrownBy(() -> links.forScan("broken")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 만든_QR_이미지를_다시_읽으면_같은_링크가_나온다() throws Exception {
        String url = links.forScan("onz-simulation-bar.2.oCu_lwcMED9HYpWwN9CWXYb3k8VgPUbByZJPkK2wGyk");
        String uri = QrCodes.pngDataUri(url, 400);
        assertThat(uri).startsWith("data:image/png;base64,");
        byte[] png = Base64.getDecoder().decode(uri.substring(uri.indexOf(',') + 1));
        var img = ImageIO.read(new ByteArrayInputStream(png));
        var decoded = new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(img))));
        assertThat(decoded.getText()).isEqualTo(url);
    }
}
