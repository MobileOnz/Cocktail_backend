package com.application.domain.drink.service;

import com.application.common.exception.custom.CustomApiException;
import com.application.common.upload.ImageStorage;
import com.application.domain.bar.entity.Bar;
import com.application.domain.bar.entity.BarVisitSession;
import com.application.domain.bar.repository.BarRepository;
import com.application.domain.bar.repository.BarVisitSessionRepository;
import com.application.domain.cocktail.entity.Cocktail;
import com.application.domain.cocktail.repository.CocktailRepository;
import com.application.domain.drink.dto.DrinkLogCreateRequest;
import com.application.domain.drink.dto.DrinkLogDto;
import com.application.domain.drink.entity.DrinkLog;
import com.application.domain.drink.repository.DrinkLogBlockRepository;
import com.application.domain.drink.repository.DrinkLogReportRepository;
import com.application.domain.drink.repository.DrinkLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DrinkLogServiceTest {

    private static final long ME = 1L, OTHER = 2L, BAR_ID = 10L, COCKTAIL_ID = 100L;

    private DrinkLogRepository drinkLogs;
    private DrinkLogReportRepository reports;
    private DrinkLogBlockRepository blocks;
    private BarRepository bars;
    private BarVisitSessionRepository sessions;
    private CocktailRepository cocktails;
    private DrinkLogService service;
    private Bar bar;

    @BeforeEach
    void setUp() {
        drinkLogs = mock(DrinkLogRepository.class);
        reports = mock(DrinkLogReportRepository.class);
        blocks = mock(DrinkLogBlockRepository.class);
        bars = mock(BarRepository.class);
        sessions = mock(BarVisitSessionRepository.class);
        cocktails = mock(CocktailRepository.class);
        ImageStorage storage = new ImageStorage("build/tmp/test-uploads", "https://onz.test/uploads", 10_000_000);
        service = new DrinkLogService(drinkLogs, reports, bars, sessions, cocktails, storage, blocks);

        bar = mock(Bar.class);
        when(bar.getId()).thenReturn(BAR_ID);
        when(bar.getSlug()).thenReturn("jeongryujang");
        when(bar.getNameKo()).thenReturn("정류장");
        when(bars.findBySlugAndStatus("jeongryujang", "ACTIVE")).thenReturn(Optional.of(bar));
        when(bars.findAllById(any())).thenReturn(List.of(bar));

        Cocktail c = mock(Cocktail.class);
        when(c.getId()).thenReturn(COCKTAIL_ID);
        when(c.getKorName()).thenReturn("네그로니");
        when(cocktails.existsById(COCKTAIL_ID)).thenReturn(true);
        when(cocktails.findAllById(any())).thenReturn(List.of(c));

        when(drinkLogs.save(any())).thenAnswer(inv -> {
            DrinkLog d = inv.getArgument(0);
            ReflectionTestUtils.setField(d, "id", 7L);
            return d;
        });
    }

    private DrinkLogCreateRequest atBar(String photoUrl) {
        return new DrinkLogCreateRequest("jeongryujang", COCKTAIL_ID, null, 5, photoUrl, "좋았다");
    }

    @Test
    @DisplayName("최근 QR 방문 세션이 있으면 방문 인증된 기록이 된다")
    void verifiedWhenRecentQrSession() {
        BarVisitSession s = mock(BarVisitSession.class);
        when(s.getIssuedAt()).thenReturn(LocalDateTime.now().minusHours(1));
        when(sessions.findByBarIdAndMemberIdAndRevokedFalse(BAR_ID, ME)).thenReturn(Optional.of(s));

        DrinkLogDto dto = service.create(ME, atBar(null));

        assertThat(dto.verified()).isTrue();
        assertThat(dto.barSlug()).isEqualTo("jeongryujang");
        assertThat(dto.cocktailName()).isEqualTo("네그로니");
        assertThat(dto.mine()).isTrue();
    }

    @Test
    @DisplayName("QR 세션이 없거나 오래됐으면 인증되지 않는다")
    void notVerifiedWithoutFreshSession() {
        BarVisitSession old = mock(BarVisitSession.class);
        when(old.getIssuedAt()).thenReturn(LocalDateTime.now().minusDays(2));
        when(sessions.findByBarIdAndMemberIdAndRevokedFalse(BAR_ID, ME)).thenReturn(Optional.of(old));

        assertThat(service.create(ME, atBar(null)).verified()).isFalse();
    }

    @Test
    @DisplayName("이 서버가 저장하지 않은 사진 URL 은 거절한다")
    void rejectsForeignPhotoUrl() {
        assertThatThrownBy(() -> service.create(ME, atBar("https://evil.example/x.jpg")))
                .isInstanceOf(CustomApiException.class);
        verify(drinkLogs, never()).save(any());
    }

    @Test
    @DisplayName("이 서버의 사진 URL 은 받는다")
    void acceptsOwnPhotoUrl() {
        DrinkLogDto dto = service.create(ME, atBar("https://onz.test/uploads/drinks/2026/11/a.jpg"));
        assertThat(dto.photoUrl()).endsWith("a.jpg");
    }

    @Test
    @DisplayName("칵테일도 직접 쓴 이름도 없으면 거절한다")
    void requiresDrinkName() {
        assertThatThrownBy(() -> service.create(ME, new DrinkLogCreateRequest(null, null, "  ", null, null, null)))
                .isInstanceOf(CustomApiException.class);
    }

    @Test
    @DisplayName("별점은 1~5만")
    void ratingRange() {
        assertThatThrownBy(() -> service.create(ME, new DrinkLogCreateRequest(null, null, "하이볼", 6, null, null)))
                .isInstanceOf(CustomApiException.class);
    }

    @Test
    @DisplayName("하루 한도를 넘으면 거절한다")
    void dailyLimit() {
        when(drinkLogs.countByMemberIdAndCreatedAtAfter(eq(ME), any())).thenReturn((long) DrinkLogService.DAILY_LIMIT);
        assertThatThrownBy(() -> service.create(ME, atBar(null))).isInstanceOf(CustomApiException.class);
    }

    @Test
    @DisplayName("신고가 3건 쌓이면 자동으로 숨겨진다")
    void autoHideAfterReports() {
        DrinkLog d = DrinkLog.create(OTHER, BAR_ID, COCKTAIL_ID, null, 4, null, null, false);
        when(drinkLogs.findById(7L)).thenReturn(Optional.of(d));
        when(reports.existsByDrinkLogIdAndReporterMemberId(eq(7L), anyLong())).thenReturn(false);

        service.report(3L, 7L, "부적절");
        service.report(4L, 7L, null);
        assertThat(d.isVisible()).isTrue();
        service.report(5L, 7L, null);
        assertThat(d.isVisible()).isFalse();
    }

    @Test
    @DisplayName("같은 사람이 다시 신고해도 한 번만 센다")
    void reportIsIdempotent() {
        DrinkLog d = DrinkLog.create(OTHER, BAR_ID, COCKTAIL_ID, null, 4, null, null, false);
        when(drinkLogs.findById(7L)).thenReturn(Optional.of(d));
        when(reports.existsByDrinkLogIdAndReporterMemberId(7L, ME)).thenReturn(true);

        service.report(ME, 7L, null);
        assertThat(d.getReportCount()).isZero();
    }

    @Test
    @DisplayName("내 기록은 신고할 수 없고, 남의 기록은 지울 수 없다")
    void ownershipRules() {
        DrinkLog mine = DrinkLog.create(ME, BAR_ID, COCKTAIL_ID, null, 4, null, null, false);
        when(drinkLogs.findById(7L)).thenReturn(Optional.of(mine));
        assertThatThrownBy(() -> service.report(ME, 7L, null)).isInstanceOf(CustomApiException.class);
        assertThatThrownBy(() -> service.delete(OTHER, 7L)).isInstanceOf(CustomApiException.class);
        service.delete(ME, 7L);
        verify(drinkLogs).delete(mine);
    }

    @Test
    @DisplayName("내 기록 페이지: 한 장 더 읽어서 다음 커서를 정한다")
    void minePaging() {
        DrinkLog a = DrinkLog.create(ME, null, null, "집 하이볼", 3, null, null, false);
        DrinkLog b = DrinkLog.create(ME, null, null, "집 진토닉", 4, null, null, false);
        DrinkLog c = DrinkLog.create(ME, null, null, "집 마티니", 5, null, null, false);
        ReflectionTestUtils.setField(a, "id", 30L);
        ReflectionTestUtils.setField(b, "id", 20L);
        ReflectionTestUtils.setField(c, "id", 10L);
        when(drinkLogs.findMine(eq(ME), isNull(), any())).thenReturn(List.of(a, b, c));
        when(drinkLogs.countByMemberId(ME)).thenReturn(3L);

        var page = service.mine(ME, null, 2);

        assertThat(page.items()).extracting(DrinkLogDto::cocktailName).containsExactly("집 하이볼", "집 진토닉");
        assertThat(page.nextCursor()).isEqualTo(20L);
        assertThat(page.total()).isEqualTo(3L);
        assertThat(page.items().get(0).barSlug()).isNull();
    }

    @Test
    @DisplayName("작성자를 차단하면 차단 기록이 남고 신고로도 접수된다")
    void blockAuthorSavesBlockAndReports() {
        DrinkLog d = DrinkLog.create(OTHER, BAR_ID, COCKTAIL_ID, null, 4, null, null, false);
        when(drinkLogs.findById(7L)).thenReturn(Optional.of(d));

        service.blockAuthor(ME, 7L);

        verify(blocks).save(argThat(b -> b.getBlockerMemberId() == ME && b.getBlockedMemberId() == OTHER));
        verify(reports).save(any());
        assertThat(d.getReportCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("이미 차단한 작성자는 다시 저장하지 않는다")
    void blockAuthorIdempotent() {
        DrinkLog d = DrinkLog.create(OTHER, BAR_ID, COCKTAIL_ID, null, 4, null, null, false);
        when(drinkLogs.findById(7L)).thenReturn(Optional.of(d));
        when(blocks.existsByBlockerMemberIdAndBlockedMemberId(ME, OTHER)).thenReturn(true);

        service.blockAuthor(ME, 7L);

        verify(blocks, never()).save(any());
    }

    @Test
    @DisplayName("내 기록의 작성자(나)는 차단할 수 없다")
    void cannotBlockSelf() {
        DrinkLog d = DrinkLog.create(ME, BAR_ID, COCKTAIL_ID, null, 4, null, null, false);
        when(drinkLogs.findById(7L)).thenReturn(Optional.of(d));

        assertThatThrownBy(() -> service.blockAuthor(ME, 7L)).isInstanceOf(CustomApiException.class);
        verify(blocks, never()).save(any());
    }

    @Test
    @DisplayName("바 기록 목록에서 차단한 작성자를 뺀다. 차단이 없으면 기존 조회를 쓴다")
    void forBarExcludesBlocked() {
        when(blocks.findBlockedIds(ME)).thenReturn(List.of(OTHER));
        service.forBar("jeongryujang", 20, ME);
        verify(drinkLogs).findByBarIdAndStatusAndMemberIdNotInOrderByCreatedAtDesc(
                eq(BAR_ID), eq(DrinkLog.VISIBLE), eq(List.of(OTHER)), any());

        service.forBar("jeongryujang", 20, null);
        verify(drinkLogs).findByBarIdAndStatusOrderByCreatedAtDesc(eq(BAR_ID), eq(DrinkLog.VISIBLE), any());
        verify(blocks, times(1)).findBlockedIds(any());
    }
}
