package com.application.domain.magazine.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 편집자가 붙여 넣는 온갖 공유 링크가 한 가지 형태로 저장되는지 (#154). */
class VideoLinksTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://youtube.com/watch?feature=share&v=dQw4w9WgXcQ&t=10",
            "https://m.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://youtu.be/dQw4w9WgXcQ?si=abcDEF123",
            "youtu.be/dQw4w9WgXcQ",
            "https://www.youtube.com/embed/dQw4w9WgXcQ",
            "https://www.youtube.com/live/dQw4w9WgXcQ?feature=shared",
            "  https://youtu.be/dQw4w9WgXcQ  ",
    })
    void 유튜브_링크는_watch_주소와_썸네일로_정리된다(String raw) {
        VideoLinks.Video v = VideoLinks.normalize(raw);
        assertThat(v.url()).isEqualTo("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        assertThat(v.thumbnail()).isEqualTo("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg");
    }

    @Test
    void 쇼츠는_쇼츠_주소로_남는다_세로_영상이라_앱이_비율을_다르게_잡는다() {
        assertThat(VideoLinks.normalize("https://youtube.com/shorts/dQw4w9WgXcQ?si=x").url())
                .isEqualTo("https://www.youtube.com/shorts/dQw4w9WgXcQ");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://www.instagram.com/reel/C1a2B3c4D5e/?igsh=MWQ1ZGUxMzBkMA==",
            "https://instagram.com/reels/C1a2B3c4D5e",
            "https://www.instagram.com/onz_cocktail/reel/C1a2B3c4D5e/",
    })
    void 인스타_릴스는_reel_주소로_정리되고_썸네일은_없다(String raw) {
        VideoLinks.Video v = VideoLinks.normalize(raw);
        assertThat(v.url()).isEqualTo("https://www.instagram.com/reel/C1a2B3c4D5e/");
        assertThat(v.thumbnail()).isNull();
    }

    @Test
    void 인스타_게시물도_받는다() {
        assertThat(VideoLinks.normalize("https://www.instagram.com/p/C1a2B3c4D5e/").url())
                .isEqualTo("https://www.instagram.com/p/C1a2B3c4D5e/");
    }

    @Test
    void 비어_있으면_영상_없음() {
        assertThat(VideoLinks.normalize(null)).isNull();
        assertThat(VideoLinks.normalize("   ")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://vimeo.com/123456",
            "https://www.youtube.com/@onz",
            "https://www.instagram.com/onz_cocktail/",
            "https://evil.example/youtube.com/watch?v=dQw4w9WgXcQ",
            "javascript:alert(1)",
    })
    void 유튜브_인스타_영상이_아니면_되묻는다(String raw) {
        assertThatThrownBy(() -> VideoLinks.normalize(raw))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("유튜브나 인스타그램");
    }
}
