-- 잔 기록 작성자 차단 (앱스토어 가이드라인 1.2: UGC 는 신고 + 사용자 차단이 함께 있어야 한다)
--  차단한 회원에게는 그 작성자의 기록이 바 페이지 "여기서 마신 잔"에서 빠진다.
--  앱에는 작성자 id 를 내보내지 않으므로, 차단은 기록 id 로 요청하고 서버가 작성자를 찾는다.
CREATE TABLE drink_log_block (
    id                 bigserial  PRIMARY KEY,
    blocker_member_id  bigint     NOT NULL REFERENCES member (id) ON DELETE CASCADE,
    blocked_member_id  bigint     NOT NULL REFERENCES member (id) ON DELETE CASCADE,
    created_at         timestamp  NOT NULL DEFAULT now(),
    CONSTRAINT uk_drink_log_block UNIQUE (blocker_member_id, blocked_member_id)
);
