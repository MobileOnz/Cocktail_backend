-- 바 공유 링크(/b/{slug}) 집계. 사장님이 인스타 프로필·스토리에 건 링크가 손님을 몇 명 데려왔는지
-- 사장님 화면에 보여 주려고 센다. 누가 눌렀는지는 남기지 않는다(회원·IP·기기 정보 없음).
--   VIEW    : 공유 페이지가 열림 (링크 미리보기 봇은 세지 않는다)
--   APP     : '앱에서 열기'
--   IOS     : App Store 로
--   ANDROID : Google Play 로
CREATE TABLE bar_share_event (
    id          bigserial    PRIMARY KEY,
    bar_id      bigint       NOT NULL REFERENCES bar (id) ON DELETE CASCADE,
    kind        varchar(16)  NOT NULL,
    created_at  timestamp    NOT NULL DEFAULT now()
);
CREATE INDEX ix_bar_share_event_bar ON bar_share_event (bar_id, created_at DESC);
