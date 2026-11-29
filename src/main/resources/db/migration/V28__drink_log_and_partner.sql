-- 마신 잔 체크인 + 바 파트너 계정 (설계서 2026-11-01)
--  · drink_log        : 바에서(또는 집에서) 마신 잔 기록. 앱의 새 핵심 기능
--  · drink_log_report : 사진·메모 신고 (앱스토어 UGC 요건). 같은 회원은 같은 기록을 한 번만 신고
--  · bar.area / bar.notice : 동네 이름, 사장님 공지(이벤트·게스트 바텐더)
--  · admin_user.bar_id : role=PARTNER 계정이 관리하는 바. ADMIN/SUPER 는 NULL

CREATE TABLE drink_log (
    id            bigserial    PRIMARY KEY,
    member_id     bigint       NOT NULL REFERENCES member (id) ON DELETE CASCADE,
    bar_id        bigint       REFERENCES bar (id) ON DELETE SET NULL,   -- NULL = 집에서
    cocktail_id   bigint       REFERENCES cocktail (id) ON DELETE SET NULL,
    custom_name   varchar(80),                                          -- 목록에 없는 잔
    rating        smallint     CHECK (rating BETWEEN 1 AND 5),
    photo_url     varchar(500),
    memo          varchar(200),
    verified      boolean      NOT NULL DEFAULT false,                  -- QR 방문 세션이 있었는가
    status        varchar(20)  NOT NULL DEFAULT 'VISIBLE',              -- VISIBLE | HIDDEN
    report_count  integer      NOT NULL DEFAULT 0,
    created_at    timestamp    NOT NULL DEFAULT now(),
    CONSTRAINT ck_drink_log_name CHECK (cocktail_id IS NOT NULL OR custom_name IS NOT NULL)
);
CREATE INDEX ix_drink_log_bar ON drink_log (bar_id, created_at DESC);
CREATE INDEX ix_drink_log_member ON drink_log (member_id, id DESC);

CREATE TABLE drink_log_report (
    id                  bigserial    PRIMARY KEY,
    drink_log_id        bigint       NOT NULL REFERENCES drink_log (id) ON DELETE CASCADE,
    reporter_member_id  bigint       NOT NULL,
    reason              varchar(200),
    created_at          timestamp    NOT NULL DEFAULT now(),
    CONSTRAINT uk_drink_log_report UNIQUE (drink_log_id, reporter_member_id)
);

ALTER TABLE bar
    ADD COLUMN area   varchar(40),
    ADD COLUMN notice varchar(300);

ALTER TABLE admin_user
    ADD COLUMN bar_id bigint REFERENCES bar (id) ON DELETE SET NULL;
