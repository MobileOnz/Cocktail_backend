-- 바 탭 정체성("주변에서 무드에 맞는 바 추천")에 필요한 프로필 (#149).
-- 바 사장님 인터뷰지 항목과 1:1 — 인터뷰 답이 그대로 이 컬럼들로 들어간다.
-- 메뉴판(bar_menu_*)은 쓰지 않는다: 메뉴 업로드는 하지 않기로 했다.
ALTER TABLE bar
    ADD COLUMN moods        jsonb        NOT NULL DEFAULT '[]'::jsonb,  -- 무드 태그 ["조용한 대화","혼술",...]
    ADD COLUMN styles       jsonb        NOT NULL DEFAULT '[]'::jsonb,  -- 스타일 태그 ["클래식","시그니처",...]
    ADD COLUMN tagline      varchar(120),                               -- 한 줄 소개
    ADD COLUMN price_band   varchar(60),
    ADD COLUMN is_partner   boolean      NOT NULL DEFAULT false,        -- 가맹점: QR 단톡 가능
    ADD COLUMN opened_year  integer,
    ADD COLUMN heritage     text,                                       -- 이름 유래·역사
    ADD COLUMN signature    varchar(100),                               -- 대표 한 잔
    ADD COLUMN solo_friendly boolean,
    ADD COLUMN seating      varchar(100),
    ADD COLUMN bartender    varchar(120);
