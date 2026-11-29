-- 2026-09-26 에 들어온 칵테일 425종을 레코드째 지운다. 원본 105종만 남긴다.
--
-- 사진이 기존 105종 수준에 못 미쳤다. 배경이 어수선하거나(바 보케·여러 잔·소품),
-- 가니시가 원근 없이 합성돼 있었다. 생성으로 다시 뽑는 대신 그림 작가와 협업하는
-- 쪽으로 방향을 바꾸기로 했고, 그래서 이 425종은 레시피까지 함께 정리한다.
--
-- 경계는 id 105 다. 1~105 는 2026-01-12 생성분(원본), 106~530 은 2026-09-26
-- 생성분이다. created_at 으로 확인했고 겹치지 않는다.
--
-- cocktail 을 가리키는 FK 12개 중 7개가 NO ACTION 이라 삭제를 막는다.
-- 그 7개만 명시적으로 지우고 CASCADE(step/made/tool_map/guide_map)와
-- SET NULL(bar_menu_item)은 FK 에 맡긴다. cocktail_id 를 FK 없이 들고 있는
-- 테이블은 없음을 확인했다.
--
-- 되돌릴 수 없다. 적용 스크립트가 직전에 pg_dump 를 뜬다 — deploy/apply-revert-105.sh.
-- 이미지 파일도 같은 스크립트가 _removed_* 로 옮겨 보관한다.

DO $$
DECLARE
    doomed    bigint[];
    bookmarks int;
    before_n  int;
    after_n   int;
BEGIN
    SELECT count(*) INTO before_n FROM cocktail;

    SELECT array_agg(id) INTO doomed FROM cocktail WHERE id > 105;

    IF doomed IS NULL THEN
        RAISE NOTICE '지울 대상이 없다. 이미 105종만 남아 있다.';
        RETURN;
    END IF;

    -- 사용자가 담아 둔 것이 함께 사라진다. 조용히 지우지 않고 수를 남긴다.
    SELECT count(*) INTO bookmarks FROM cocktail_bookmark WHERE cocktail_id = ANY(doomed);
    RAISE NOTICE '삭제 대상 %종. 함께 사라지는 즐겨찾기 %건.', array_length(doomed, 1), bookmarks;

    -- 삭제를 막는 자식들
    DELETE FROM cocktail_bookmark WHERE cocktail_id = ANY(doomed);
    DELETE FROM cocktail_flavor   WHERE cocktail_id = ANY(doomed);
    DELETE FROM cocktail_mood     WHERE cocktail_id = ANY(doomed);
    DELETE FROM cocktail_reaction WHERE cocktail_id = ANY(doomed);
    DELETE FROM cocktail_season   WHERE cocktail_id = ANY(doomed);
    DELETE FROM cocktail_tag      WHERE cocktail_id = ANY(doomed);
    DELETE FROM ingredient        WHERE cocktail_id = ANY(doomed);

    DELETE FROM cocktail WHERE id = ANY(doomed);

    SELECT count(*) INTO after_n FROM cocktail;
    RAISE NOTICE '칵테일 %종 → %종.', before_n, after_n;
END $$;
