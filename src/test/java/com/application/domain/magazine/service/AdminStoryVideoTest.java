package com.application.domain.magazine.service;

import com.application.domain.bar.repository.BarRepository;
import com.application.domain.magazine.entity.MagazineArticle;
import com.application.domain.magazine.repository.MagazineArticleRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** 어드민에서 영상 글을 쓰고 고칠 때 (#154). */
class AdminStoryVideoTest {

    private MagazineArticleRepository repository;
    private AdminStoryService service;

    @BeforeEach
    void setUp() {
        repository = mock(MagazineArticleRepository.class);
        when(repository.save(any())).thenAnswer(inv -> {
            MagazineArticle a = inv.getArgument(0);
            a.setId(1L);
            return a;
        });
        service = new AdminStoryService(repository, mock(BarRepository.class));
    }

    private MagazineArticle create(String markdown, String videoUrl) {
        service.createArticle("NEWS", null, "제목", null, markdown, videoUrl, null, null, LocalDateTime.now(), true);
        ArgumentCaptor<MagazineArticle> saved = ArgumentCaptor.forClass(MagazineArticle.class);
        verify(repository).save(saved.capture());
        return saved.getValue();
    }

    @Test
    void 본문_없이_영상만으로_발행할_수_있고_유튜브_썸네일이_대표_사진이_된다() {
        MagazineArticle a = create("", "https://youtu.be/dQw4w9WgXcQ?si=x");
        assertThat(VideoLinks.fromRefs(a.getRefs())).isEqualTo("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        assertThat(a.getThumbnail()).isEqualTo("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg");
        assertThat(a.getHeroImage()).isEqualTo(a.getThumbnail());
        assertThat(a.getStatus()).isEqualTo("PUBLISHED");
    }

    @Test
    void 본문에_사진이_있으면_그_사진이_대표_사진이다() {
        MagazineArticle a = create("![](https://img.example/a.webp)\n\n소개 한 줄", "https://youtu.be/dQw4w9WgXcQ");
        assertThat(a.getThumbnail()).isEqualTo("https://img.example/a.webp");
    }

    @Test
    void 영상_링크를_비우면_영상_없는_글이다() {
        assertThat(VideoLinks.fromRefs(create("본문", "  ").getRefs())).isNull();
    }

    @Test
    void 엉뚱한_링크는_저장하지_않는다() {
        assertThatThrownBy(() -> service.createArticle("NEWS", null, "제목", null, "", "https://vimeo.com/1",
                null, null, LocalDateTime.now(), true))
                .isInstanceOf(IllegalArgumentException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void 수정_화면에서_영상_썸네일은_본문_사진으로_되살아나지_않는다() {
        MagazineArticle a = create("", "https://youtu.be/dQw4w9WgXcQ");
        when(repository.findById(1L)).thenReturn(Optional.of(a));

        Map<String, Object> form = service.get(1L);
        assertThat(form.get("video_url")).isEqualTo("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        assertThat((String) form.get("content")).doesNotContain("ytimg");

        // 영상을 바꾸면 썸네일도 새 영상 것으로 바뀐다 (옛 썸네일이 본문 사진으로 굳지 않는다)
        service.updateArticle(1L, "NEWS", null, "제목", null, (String) form.get("content"),
                "https://youtu.be/AAAAAAAAAAA", null, null, LocalDateTime.now(), true);
        assertThat(a.getThumbnail()).isEqualTo("https://i.ytimg.com/vi/AAAAAAAAAAA/hqdefault.jpg");
    }

    @Test
    void 상세_응답의_출처에_영상_링크가_붙어_구_앱도_영상으로_갈_수_있다() throws Exception {
        String refs = MagazineService.refsWithVideoLink(
                "{\"sources\":[{\"title\":\"원문\",\"url\":\"https://a.example\"}],\"cocktail_ids\":[3]}",
                "https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        JsonNode n = new ObjectMapper().readTree(refs);
        assertThat(n.path("sources").get(0).path("url").asText()).isEqualTo("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        assertThat(n.path("sources").get(0).path("title").asText()).isEqualTo("유튜브에서 영상 보기");
        assertThat(n.path("sources").get(1).path("title").asText()).isEqualTo("원문");
        assertThat(n.path("cocktail_ids").get(0).asInt()).isEqualTo(3);

        assertThat(MagazineService.refsWithVideoLink("{}", null)).isEqualTo("{}");
        assertThat(new ObjectMapper().readTree(MagazineService.refsWithVideoLink(null,
                "https://www.instagram.com/reel/C1a2B3c4D5e/")).path("sources").get(0).path("title").asText())
                .isEqualTo("인스타그램에서 영상 보기");
    }
}
