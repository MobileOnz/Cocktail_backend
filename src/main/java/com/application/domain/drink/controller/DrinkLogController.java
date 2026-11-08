package com.application.domain.drink.controller;

import com.application.common.auth.dto.oauth2Dto.CustomOAuth2User;
import com.application.common.response.ResponseDto;
import com.application.common.upload.ImageStorage;
import com.application.domain.bar.support.BarMemberResolver;
import com.application.domain.drink.dto.DrinkLogCreateRequest;
import com.application.domain.drink.dto.DrinkLogDto;
import com.application.domain.drink.dto.DrinkLogPageDto;
import com.application.domain.drink.service.DrinkLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v2")
@RequiredArgsConstructor
@Tag(name = "DrinkLog", description = "마신 잔 체크인")
public class DrinkLogController {

    private final DrinkLogService drinkLogService;
    private final ImageStorage imageStorage;
    private final BarMemberResolver memberResolver;
    private final com.application.domain.cocktail.repository.CocktailRepository cocktailRepository;

    @Operation(summary = "체크인 사진 업로드", description = "multipart 'file'. JPG/PNG/WebP, 10MB 이하. 긴 변 1600px 로 줄여 저장")
    @PostMapping(value = "/uploads/drink-photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResponseDto<Map<String, String>>> uploadPhoto(
            @RequestPart("file") MultipartFile file,
            @AuthenticationPrincipal(errorOnInvalidType = false) CustomOAuth2User principal) {
        memberResolver.resolveIdOrThrow(principal);
        String url = imageStorage.store(file, "drinks");
        return ResponseEntity.ok(ResponseDto.onSuccess("사진 업로드 성공", Map.of("url", url)));
    }

    @Operation(summary = "마신 잔 기록", description = "cocktailId 또는 customName 필수. barSlug 가 없으면 집에서 마신 잔")
    @PostMapping("/drink-logs")
    public ResponseEntity<ResponseDto<DrinkLogDto>> create(
            @RequestBody DrinkLogCreateRequest request,
            @AuthenticationPrincipal(errorOnInvalidType = false) CustomOAuth2User principal) {
        Long memberId = memberResolver.resolveIdOrThrow(principal);
        return ResponseEntity.ok(ResponseDto.onSuccess("기록했어요", drinkLogService.create(memberId, request)));
    }

    @Operation(summary = "나의 잔 기록", description = "id DESC 커서 페이징. nextCursor 가 null 이면 끝")
    @GetMapping("/me/drink-logs")
    public ResponseEntity<ResponseDto<DrinkLogPageDto>> mine(
            @RequestParam(required = false) Long cursor,
            @RequestParam(required = false, defaultValue = "20") Integer limit,
            @AuthenticationPrincipal(errorOnInvalidType = false) CustomOAuth2User principal) {
        Long memberId = memberResolver.resolveIdOrThrow(principal);
        return ResponseEntity.ok(ResponseDto.onSuccess("나의 잔 기록 조회 성공", drinkLogService.mine(memberId, cursor, limit)));
    }

    @Operation(summary = "기록 삭제", description = "본인 기록만")
    @DeleteMapping("/drink-logs/{id}")
    public ResponseEntity<ResponseDto<Boolean>> delete(
            @PathVariable Long id,
            @AuthenticationPrincipal(errorOnInvalidType = false) CustomOAuth2User principal) {
        Long memberId = memberResolver.resolveIdOrThrow(principal);
        drinkLogService.delete(memberId, id);
        return ResponseEntity.ok(ResponseDto.onSuccess("삭제했어요", true));
    }

    public record ReportBody(String reason) {}

    @Operation(summary = "기록 신고", description = "같은 기록은 한 번만. 3건이 쌓이면 자동 숨김")
    @PostMapping("/drink-logs/{id}/report")
    public ResponseEntity<ResponseDto<Boolean>> report(
            @PathVariable Long id,
            @RequestBody(required = false) ReportBody body,
            @AuthenticationPrincipal(errorOnInvalidType = false) CustomOAuth2User principal) {
        Long memberId = memberResolver.resolveIdOrThrow(principal);
        drinkLogService.report(memberId, id, body == null ? null : body.reason());
        return ResponseEntity.ok(ResponseDto.onSuccess("신고했어요", true));
    }

    @Operation(summary = "기록 작성자 차단", description = "그 작성자의 기록이 내게 보이지 않는다. 신고로도 접수된다")
    @PostMapping("/drink-logs/{id}/block")
    public ResponseEntity<ResponseDto<Boolean>> block(
            @PathVariable Long id,
            @AuthenticationPrincipal(errorOnInvalidType = false) CustomOAuth2User principal) {
        Long memberId = memberResolver.resolveIdOrThrow(principal);
        drinkLogService.blockAuthor(memberId, id);
        return ResponseEntity.ok(ResponseDto.onSuccess("차단했어요", true));
    }

    /** 잔 고르기 목록. /cocktails/names 는 자동완성용 일련번호라 진짜 id 가 아니어서 따로 둔다. */
    public record CocktailOption(Long id, String name, String nameEn, String image) {}

    @Operation(summary = "체크인용 칵테일 목록", description = "진짜 칵테일 id + 한글/영문 이름 + 사진")
    @GetMapping("/drink-logs/cocktail-options")
    public ResponseEntity<ResponseDto<List<CocktailOption>>> cocktailOptions() {
        List<CocktailOption> list = cocktailRepository.findAll(org.springframework.data.domain.Sort.by("korName")).stream()
                .map(c -> new CocktailOption(c.getId(), c.getKorName(), c.getEngName(), c.getImageUrl()))
                .toList();
        return ResponseEntity.ok(ResponseDto.onSuccess("칵테일 목록 조회 성공", list));
    }

    @Operation(summary = "여기서 마신 잔", description = "바에서 공개된 기록, 최신순")
    @GetMapping("/bars/{slug}/drinks")
    public ResponseEntity<ResponseDto<List<DrinkLogDto>>> forBar(
            @PathVariable String slug,
            @RequestParam(required = false, defaultValue = "20") Integer limit,
            @AuthenticationPrincipal(errorOnInvalidType = false) CustomOAuth2User principal) {
        Long memberId = memberResolver.resolveIdOrNull(principal);
        return ResponseEntity.ok(ResponseDto.onSuccess("바 체크인 조회 성공", drinkLogService.forBar(slug, limit, memberId)));
    }
}
