package com.application.domain.admin.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;

/**
 * 주소 → 위도·경도. 비개발자가 바를 등록할 때 좌표를 손으로 찾지 않게.
 * KAKAO_REST_API_KEY 가 있으면 카카오 로컬(한국 주소 정확), 없으면 OpenStreetMap Nominatim(키 불필요, 정확도 낮음).
 * 어드민에서 사람이 누를 때만 부르므로 호출량은 미미하다.
 */
@Slf4j
@Component
public class Geocoder {

    public record Result(double lat, double lng, String label) {}

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private final String kakaoKey;

    public Geocoder(@Value("${KAKAO_REST_API_KEY:}") String kakaoKey) {
        this.kakaoKey = kakaoKey;
    }

    public Optional<Result> lookup(String address) {
        if (address == null || address.isBlank()) return Optional.empty();
        String q = address.strip();
        try {
            if (!kakaoKey.isBlank()) {
                Optional<Result> k = kakao(q);
                if (k.isPresent()) return k;
            }
            return nominatim(q);
        } catch (Exception e) {
            log.warn("[geocode] 실패 q={} err={}", q, e.toString());
            return Optional.empty();
        }
    }

    private Optional<Result> kakao(String q) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(
                        "https://dapi.kakao.com/v2/local/search/address.json?query=" + enc(q)))
                .header("Authorization", "KakaoAK " + kakaoKey)
                .timeout(Duration.ofSeconds(5)).GET().build();
        JsonNode doc = MAPPER.readTree(http.send(req, HttpResponse.BodyHandlers.ofString()).body()).path("documents");
        if (!doc.isArray() || doc.isEmpty()) return Optional.empty();
        JsonNode d = doc.get(0);
        return Optional.of(new Result(d.path("y").asDouble(), d.path("x").asDouble(), d.path("address_name").asText(q)));
    }

    private Optional<Result> nominatim(String q) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(
                        "https://nominatim.openstreetmap.org/search?format=json&limit=1&countrycodes=kr&q=" + enc(q)))
                .header("User-Agent", "onz-admin/1.0 (onz-cocktail.kr)")
                .header("Accept-Language", "ko")
                .timeout(Duration.ofSeconds(6)).GET().build();
        JsonNode arr = MAPPER.readTree(http.send(req, HttpResponse.BodyHandlers.ofString()).body());
        if (!arr.isArray() || arr.isEmpty()) return Optional.empty();
        JsonNode d = arr.get(0);
        return Optional.of(new Result(d.path("lat").asDouble(), d.path("lon").asDouble(), d.path("display_name").asText(q)));
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
