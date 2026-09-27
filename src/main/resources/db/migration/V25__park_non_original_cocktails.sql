-- 원본 105종만 보이게 하고 나머지 425종은 감춘다. 레코드는 지우지 않는다.
--
-- 회의 결과다. 2026-09-26 에 들어온 425종은 사진이 기존 105종 수준에 못 미친다.
-- 배경이 어수선하거나(바 보케·여러 잔·소품), 가니시가 원근 없이 합성돼 있다.
-- 사진을 천천히 다시 뽑기로 했고, 그때까지는 목록에 내보내지 않는다.
--
-- 지우지 않는 이유: 문제는 사진뿐이고 레시피는 멀쩡하다. 425종의 재료·제조법·
-- 도수·잔은 그대로 쓸 수 있다. 지워 버리면 사진을 다시 뽑아도 되살릴 게 없다.
--
-- 감추는 방법: image_url 을 비운다. 앱이 사진 없는 칵테일을 둘러보기 목록에서
-- 거르므로(onlyWithImage — 전체목록·검색·홈), 이것만으로 105종만 남는다.
-- 상세 화면은 그대로 열린다. 공유 링크나 즐겨찾기로 도달할 수 있어야 한다.
--
-- 되살리는 법: 사진을 다시 뽑아 올릴 때마다 한 건씩
--     UPDATE cocktail SET image_url = '...' WHERE id = <id>;
-- 통째로 되돌리려면
--     UPDATE cocktail c SET image_url = p.image_url
--       FROM cocktail_image_parked p WHERE p.cocktail_id = c.id;
--
-- 경계는 id 105 다. 1~105 는 2026-01-12 생성분(원본), 106~530 은 2026-09-26
-- 생성분이다. 겹치지 않는다.

CREATE TABLE IF NOT EXISTS cocktail_image_parked (
    cocktail_id bigint PRIMARY KEY REFERENCES cocktail(id) ON DELETE CASCADE,
    image_url   text        NOT NULL,
    parked_at   timestamptz NOT NULL DEFAULT now()
);

COMMENT ON TABLE cocktail_image_parked IS
    '사진 품질 때문에 잠시 내려둔 칵테일의 원래 image_url. 다시 뽑아 올리면 여기서 되살린다.';

DO $$
DECLARE
    parked int;
    visible int;
BEGIN
    -- 이미 비어 있는 것(V23·V24 에서 내린 33종)은 보관할 URL 이 없다. 건너뛴다.
    INSERT INTO cocktail_image_parked (cocktail_id, image_url)
    SELECT id, image_url
      FROM cocktail
     WHERE id > 105
       AND image_url IS NOT NULL
    ON CONFLICT (cocktail_id) DO NOTHING;

    GET DIAGNOSTICS parked = ROW_COUNT;

    UPDATE cocktail
       SET image_url = NULL,
           updated_at = now()
     WHERE id > 105
       AND image_url IS NOT NULL;

    SELECT count(*) INTO visible FROM cocktail WHERE image_url IS NOT NULL;

    RAISE NOTICE 'URL 보관 %건. 목록에 남는 칵테일 %종.', parked, visible;
END $$;
