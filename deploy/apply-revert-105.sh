#!/usr/bin/env bash
#
# 2026-09-26 에 들어온 칵테일 425종을 지우고 원본 105종으로 되돌린다.
# SSH 가 열리면 이 스크립트 하나만 실행하면 된다.
#
#   ./deploy/apply-revert-105.sh
#
# 하는 일
#   1. SSH 확인 (안 되면 IP 문제라고 알려주고 멈춤)
#   2. 적용 전 pg_dump 전체 백업 — 되돌릴 유일한 수단이다
#   3. 지울 425종의 이미지 파일명을 먼저 뽑아 둔다 (지우고 나면 알 수 없다)
#   4. V25 적용 — DB 에서 425종 삭제
#   5. 이미지 파일을 _removed_revert105_* 로 이동 (지우지 않고 보관)
#   6. 검증 — 105종 남았는지, 이미지 105장 다 살아 있는지
#
set -euo pipefail

HOST=ubuntu@3.39.102.6
KEY=~/.ssh/onz-key.pem
PG='sudo docker exec -i postgres-cocktail'
DB='-U root -d cocktail-postgres'
SQL_FILE="$(dirname "$0")/../src/main/resources/db/migration/V25__revert_to_original_105.sql"
STAMP=$(date +%Y%m%d_%H%M%S)

say() { printf '  %s\n' "$*"; }
# stdin 을 쓰지 않는 호출. -n 이 없으면 ssh 가 스크립트의 stdin 을 통째로 삼킨다.
remote()      { ssh -n -o StrictHostKeyChecking=no -i "$KEY" "$HOST" "$@"; }
# stdin 으로 SQL·목록을 흘려보내는 호출.
remote_stdin() { ssh    -o StrictHostKeyChecking=no -i "$KEY" "$HOST" "$@"; }

# ── 1. SSH ────────────────────────────────────────────────────────────────
say "SSH 확인..."
if ! ssh -n -o StrictHostKeyChecking=no -o ConnectTimeout=8 -i "$KEY" "$HOST" true 2>/dev/null; then
  cat <<'MSG'
  ❌ SSH 안 됨.

  권한 문제가 아니라 현재 IP 가 시큐리티 그룹에 없어서다.
  집(등록된 회선)으로 돌아가거나, AWS 콘솔에서 지금 IP 를 22번 포트에 추가하면 된다.
      현재 IP 확인: curl -s https://api.ipify.org
MSG
  exit 1
fi
say "✅ 접속됨"

# ── 되돌릴 수 없는 작업이다. 한 번 묻는다. ───────────────────────────────
before=$(remote "$PG psql $DB -t -A -c 'select count(*) from cocktail'")
say ""
say "현재 칵테일 ${before}종 → 105종으로 되돌린다. 레시피까지 지운다."
say "백업은 뜨지만 되돌리려면 백업 복원뿐이다."
printf '  계속하려면 105 를 입력: '
read -r confirm
[ "$confirm" = "105" ] || { say "취소."; exit 1; }

# ── 2. 백업 ───────────────────────────────────────────────────────────────
say "백업 중..."
remote "$PG pg_dump $DB | sudo tee /var/onz/backup_before_revert105_${STAMP}.sql > /dev/null \
        && sudo ls -lh /var/onz/backup_before_revert105_${STAMP}.sql" | sed 's/^/    /'

# ── 3. 지울 이미지 파일명 확보 (삭제 전에) ────────────────────────────────
say "지울 이미지 파일명 수집..."
remote "$PG psql $DB -t -A -c \
  \"select regexp_replace(split_part(image_url,'?',1), '^.*/', '')
      from cocktail where id > 105 and image_url is not null\"" \
  > /tmp/onz_doomed_images_${STAMP}.txt
say "이미지 $(wc -l < /tmp/onz_doomed_images_${STAMP}.txt | tr -d ' ')장"

# ── 4. DB 적용 ────────────────────────────────────────────────────────────
say "V25 적용 중..."
remote_stdin "$PG psql $DB -v ON_ERROR_STOP=1" < "$SQL_FILE" 2>&1 \
  | grep -E '^NOTICE|ERROR' | sed 's/^/    /'

# ── 5. 이미지 파일 이동 (지우지 않고 보관) ────────────────────────────────
say "이미지 파일 보관 중..."
remote_stdin "OUT=/var/onz/uploads/_removed_revert105_${STAMP}; sudo mkdir -p \$OUT; \
        while read -r f; do [ -n \"\$f\" ] && [ -f /var/onz/uploads/cocktails/\$f ] && \
          sudo mv /var/onz/uploads/cocktails/\$f \$OUT/ || true; done; \
        echo \"보관 \$(sudo ls \$OUT | wc -l)장 → \$OUT\"" \
  < /tmp/onz_doomed_images_${STAMP}.txt | sed 's/^/    /'

# ── 6. 검증 ───────────────────────────────────────────────────────────────
say "검증..."
read -r total withimg files <<<"$(remote "$PG psql $DB -t -A -F' ' -c \
  \"select (select count(*) from cocktail),
           (select count(*) from cocktail where image_url is not null)\"; \
  sudo ls /var/onz/uploads/cocktails | wc -l" | tr '\n' ' ')"

say "칵테일 ${total}종 / 이미지 있는 것 ${withimg}종 / 파일 ${files}장"
[ "$total" = "105" ] && say "✅ 원본 105종으로 복귀" || say "⚠️  105 가 아니다. 확인 필요."

say ""
say "앱은 별도 배포 없이 바로 반영된다(목록 API 가 DB 를 본다)."
say "단, React Query 24시간 캐시가 있어 기기 확인은 앱 삭제 후 재설치."
say "백업: /var/onz/backup_before_revert105_${STAMP}.sql"
