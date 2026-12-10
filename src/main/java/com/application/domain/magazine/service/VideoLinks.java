package com.application.domain.magazine.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 매거진 글에 붙이는 영상 링크(유튜브·인스타) 정리.
 *
 * 편집자는 공유 버튼으로 복사한 링크를 아무 형태로나 붙여 넣는다(youtu.be/…?si=…, /shorts/, /reel/ …).
 * 저장 전에 한 가지 형태로 맞춰 두면 앱은 링크를 다시 해석할 필요가 없다.
 * 지원하지 않는 링크는 저장하지 않고 편집자에게 되묻는다 — 앱에서 빈 플레이어로 보이는 것보다 낫다.
 *
 * 저장 위치는 magazine_article.refs(JSONB)의 "video_url" 이다. 컬럼을 새로 파지 않는 이유:
 * 운영(deploy)과 개발 브랜치의 Flyway 버전이 벌어져 있어, 높은 번호를 먼저 적용하면
 * 나중에 사이 번호들이 막혀 기동이 실패한다.
 */
public final class VideoLinks {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String KEY = "video_url";

    private static final Pattern YOUTUBE = Pattern.compile(
            "^https?://(?:www\\.|m\\.)?(?:youtube\\.com/(?:watch\\?(?:.*&)?v=|shorts/|embed/|live/)|youtu\\.be/)([A-Za-z0-9_-]{11})(?:[?&#/].*)?$");
    private static final Pattern YOUTUBE_SHORTS = Pattern.compile("^https?://(?:www\\.|m\\.)?youtube\\.com/shorts/.*");
    private static final Pattern INSTAGRAM = Pattern.compile(
            "^https?://(?:www\\.)?instagram\\.com/(?:[A-Za-z0-9._]+/)?(p|reels?|tv)/([A-Za-z0-9_-]+)/?(?:[?#].*)?$");

    private VideoLinks() {}

    /** 정리된 영상. thumbnail 은 유튜브만 있다(인스타는 공개 썸네일 주소가 없다). */
    public record Video(String url, String thumbnail) {}

    /**
     * 링크를 표준 형태로 바꾼다. 비어 있으면 null(영상 없음).
     *
     * @throws IllegalArgumentException 유튜브·인스타 링크가 아닐 때 (메시지는 어드민 화면에 그대로 나간다)
     */
    public static Video normalize(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String s = raw.strip();
        if (!s.startsWith("http")) s = "https://" + s;

        Matcher yt = YOUTUBE.matcher(s);
        if (yt.matches()) {
            String id = yt.group(1);
            String url = YOUTUBE_SHORTS.matcher(s).matches()
                    ? "https://www.youtube.com/shorts/" + id
                    : "https://www.youtube.com/watch?v=" + id;
            return new Video(url, "https://i.ytimg.com/vi/" + id + "/hqdefault.jpg");
        }

        Matcher ig = INSTAGRAM.matcher(s);
        if (ig.matches()) {
            String kind = ig.group(1).startsWith("reel") ? "reel" : ig.group(1);
            return new Video("https://www.instagram.com/" + kind + "/" + ig.group(2) + "/", null);
        }

        throw new IllegalArgumentException("영상 링크는 유튜브나 인스타그램 게시물 주소만 넣을 수 있어요");
    }

    /** refs 에 담긴 영상 링크. 없거나 깨진 JSON 이면 null. */
    public static String fromRefs(String refsJson) {
        if (refsJson == null || refsJson.isBlank()) return null;
        try {
            String url = MAPPER.readTree(refsJson).path(KEY).asText("");
            return url.isBlank() ? null : url;
        } catch (Exception e) {
            return null;
        }
    }

    /** refs 의 다른 값(출처·관련 글)은 그대로 두고 영상 링크만 넣거나(video) 뺀다(null). */
    public static String toRefs(String refsJson, Video video) {
        ObjectNode refs;
        try {
            JsonNode parsed = MAPPER.readTree(refsJson == null || refsJson.isBlank() ? "{}" : refsJson);
            refs = parsed instanceof ObjectNode o ? o : MAPPER.createObjectNode();
        } catch (Exception e) {
            throw new IllegalStateException("refs 가 올바른 JSON 이 아닙니다", e);
        }
        if (video == null) refs.remove(KEY);
        else refs.put(KEY, video.url());
        return refs.toString();
    }
}
