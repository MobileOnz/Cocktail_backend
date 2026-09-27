-- 사진 없는 칵테일 33종을 레코드째 지운다.
--
-- V23(배경이 어수선한 21종)과 V24(가니시가 원근 없이 합성된 12종)에서 사진을
-- 내렸다. 대체 사진이 없어 image_url 을 NULL 로 두었고, 앱은 그 자리에
-- '이미지 준비중'을 그려 왔다.
--
-- 상세 화면에서는 그게 맞다 — 사진 한 장 없다고 레시피까지 못 보게 할 이유가 없다.
-- 하지만 497장 사진 사이에 빈 카드 33개가 섞인 격자는 "덜 만든 앱"으로 읽힌다.
-- 다시 뽑기 전까지 나아질 수 없는 것들이므로 목록에서 빼기로 했다.
--
-- 참조 관계상 자식부터 지워야 한다. cocktail 을 가리키는 FK 12개 중
--   NO ACTION(삭제를 막음): bookmark / flavor / mood / reaction / season / tag / ingredient
--   CASCADE(자동 삭제)    : step / made / tool_map / guide_cocktail_map
--   SET NULL              : bar_menu_item
-- 막는 7개만 명시적으로 지우고 나머지는 FK 에 맡긴다.
-- (cocktail_id 를 FK 없이 들고 있는 테이블은 없음을 확인했다.)
--
-- image_url IS NULL 조건을 함께 둔다. 그 사이 누가 사진을 다시 넣었다면
-- 그 칵테일은 살린다 — 지우는 근거가 사라졌기 때문이다.

DO $$
DECLARE
    target_ids bigint[] := ARRAY[
        -- V23: 배경이 어수선하거나 잔이 여러 개
        113, 119, 126, 159, 191, 196, 197, 222, 245, 274, 329,
        336, 356, 381, 385, 423, 456, 460, 480, 500, 503,
        -- V24: 오브제가 원근 없이 합성됨
        180, 204, 219, 279, 311, 326, 400, 436, 479, 486, 487, 527
    ];
    doomed bigint[];
    bookmarks int;
BEGIN
    SELECT array_agg(id) INTO doomed
      FROM cocktail
     WHERE id = ANY(target_ids)
       AND image_url IS NULL;

    IF doomed IS NULL THEN
        RAISE NOTICE '지울 대상이 없다. 이미 지워졌거나 사진이 복구되었다.';
        RETURN;
    END IF;

    -- 사용자가 담아 둔 것이 함께 사라진다. 조용히 지우지 않고 수를 남긴다.
    SELECT count(*) INTO bookmarks FROM cocktail_bookmark WHERE cocktail_id = ANY(doomed);
    RAISE NOTICE '칵테일 %종 삭제. 함께 사라지는 즐겨찾기 %건.', array_length(doomed, 1), bookmarks;

    -- 삭제를 막는 자식들
    DELETE FROM cocktail_bookmark  WHERE cocktail_id = ANY(doomed);
    DELETE FROM cocktail_flavor    WHERE cocktail_id = ANY(doomed);
    DELETE FROM cocktail_mood      WHERE cocktail_id = ANY(doomed);
    DELETE FROM cocktail_reaction  WHERE cocktail_id = ANY(doomed);
    DELETE FROM cocktail_season    WHERE cocktail_id = ANY(doomed);
    DELETE FROM cocktail_tag       WHERE cocktail_id = ANY(doomed);
    DELETE FROM ingredient         WHERE cocktail_id = ANY(doomed);

    -- 나머지는 CASCADE / SET NULL 이 처리한다.
    DELETE FROM cocktail WHERE id = ANY(doomed);
END $$;
