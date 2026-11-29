-- V31: 매거진 글에 영상 링크 (#154)
-- 글을 잘 안 읽으니 뉴스 자리에 유튜브·인스타 영상을 넣는다. 어드민이 정리된 링크(VideoLinks)만 저장한다.
-- NULL = 영상 없는 글(기존 글 전부).
ALTER TABLE magazine_article ADD COLUMN video_url VARCHAR(1000);
