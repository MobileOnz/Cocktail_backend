-- 가이드 12편이 전부 #입문·#클래식만 달고 있어 매거진 태그 칩이 아무것도 걸러주지 못했다 (#149).
-- 주제별(기초·맛·이름·도구·기법·베이스·얼음·취향·홈바·바 이용)로 다시 단다. slug 기준이라 로컬·운영 동일.
-- tag 는 칵테일과 공유하는 테이블이고 type 이 CHECK 제약이라 매거진 전용 태그는 MOOD 로 둔다.
INSERT INTO tag (name, type) VALUES
  ('입문','MOOD'),('기초','MOOD'),('역사','MOOD'),('맛','MOOD'),('이름','MOOD'),('도구','MOOD'),
  ('기법','MOOD'),('바틀','MOOD'),('베이스','MOOD'),('얼음','MOOD'),('취향','MOOD'),('홈바','MOOD'),
  ('바 이용','MOOD'),('주문','MOOD')
ON CONFLICT (name) DO NOTHING;

DELETE FROM magazine_article_tag
 WHERE article_id IN (SELECT id FROM magazine_article WHERE category = 'GUIDE');

INSERT INTO magazine_article_tag (article_id, tag_id)
SELECT m.id, t.id
  FROM (VALUES
    ('guide-101','입문'),('guide-101','기초'),('guide-101','역사'),
    ('guide-102','입문'),('guide-102','기초'),('guide-102','맛'),
    ('guide-103','입문'),('guide-103','이름'),('guide-103','맛'),
    ('guide-201','이름'),('guide-201','맛'),
    ('guide-202','도구'),('guide-202','홈바'),
    ('guide-203','기법'),('guide-203','홈바'),
    ('guide-204','바틀'),('guide-204','베이스'),
    ('guide-205','베이스'),
    ('guide-301','얼음'),('guide-301','기법'),
    ('guide-302','취향'),('guide-302','맛'),
    ('guide-303','홈바'),
    ('guide-304','바 이용'),('guide-304','주문')
  ) AS x(slug, tag)
  JOIN magazine_article m ON m.slug = x.slug
  JOIN tag t ON t.name = x.tag
ON CONFLICT DO NOTHING;
