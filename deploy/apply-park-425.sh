#!/usr/bin/env bash
#
# 원본 105종만 남기고 425종을 감춘다. SSH 가 열리면 이 스크립트 하나만 실행하면 된다.
#
#   ./deploy/apply-park-425.sh
#
# 하는 일
#   1. SSH 확인 (안 되면 IP 문제라고 알려주고 멈춤)
#   2. 적용 전 pg_dump 백업 (서버에 남김)
#   3. V25 마이그레이션 SQL 적용
#   4. 결과 검증 — 목록에 보이는 칵테일이 105종인지
#
# 되돌리려면
#   ./deploy/apply-park-425.sh --restore
#
set -euo pipefail

HOST=ubuntu@3.39.102.6
KEY=~/.ssh/onz-key.pem
PG='sudo docker exec -i postgres-cocktail'
DB='-U root -d cocktail-postgres'
SQL_FILE="$(dirname "$0")/../src/main/resources/db/migration/V25__park_non_original_cocktails.sql"

say() { printf '  %s\n' "$*"; }

# ── 1. SSH ────────────────────────────────────────────────────────────────
say "SSH 확인..."
if ! ssh -o StrictHostKeyChecking=no -o ConnectTimeout=8 -i "$KEY" "$HOST" true 2>/dev/null; then
  cat <<'MSG'
  ❌ SSH 안 됨.

  권한 문제가 아니라 현재 IP 가 시큐리티 그룹에 없어서다.
  집(등록된 회선)으로 돌아가거나, AWS 콘솔에서 지금 IP 를 22번 포트에 추가하면 된다.
      현재 IP: curl -s https://api.ipify.org
MSG
  exit 1
fi
say "✅ 접속됨"

# ── 되돌리기 ──────────────────────────────────────────────────────────────
if [ "${1:-}" = "--restore" ]; then
  say "보관해 둔 URL 을 되살린다..."
  ssh -i "$KEY" "$HOST" "$PG psql $DB -v ON_ERROR_STOP=1" <<'SQL'
UPDATE cocktail c SET image_url = p.image_url, updated_at = now()
  FROM cocktail_image_parked p WHERE p.cocktail_id = c.id;
SQL
  n=$(ssh -i "$KEY" "$HOST" "$PG psql $DB -t -A -c 'select count(*) from cocktail where image_url is not null'")
  say "복원 완료. 목록에 보이는 칵테일: ${n}종"
  exit 0
fi

# ── 2. 백업 ───────────────────────────────────────────────────────────────
STAMP=$(date +%Y%m%d_%H%M%S)
say "백업 중 (적용 전)..."
ssh -i "$KEY" "$HOST" "$PG pg_dump $DB | sudo tee /var/onz/backup_before_park_${STAMP}.sql > /dev/null && sudo ls -lh /var/onz/backup_before_park_${STAMP}.sql" \
  | sed 's/^/    /'

# ── 3. 적용 ───────────────────────────────────────────────────────────────
say "V25 적용 중..."
ssh -i "$KEY" "$HOST" "$PG psql $DB -v ON_ERROR_STOP=1" < "$SQL_FILE" 2>&1 | grep -E '^NOTICE|ERROR' | sed 's/^/    /'

# ── 4. 검증 ───────────────────────────────────────────────────────────────
say "검증..."
read -r total visible parked <<<"$(ssh -i "$KEY" "$HOST" "$PG psql $DB -t -A -F' ' -c \
  \"select (select count(*) from cocktail),
           (select count(*) from cocktail where image_url is not null),
           (select count(*) from cocktail_image_parked)\"")"

say "전체 레코드 ${total}종 (지운 것 없음)"
say "목록에 보이는 것 ${visible}종"
say "보관된 URL ${parked}건"

if [ "$visible" = "105" ]; then
  say "✅ 원본 105종만 남았다."
else
  say "⚠️  105 가 아니다. 확인 필요."
fi

say ""
say "앱은 사진 없는 칵테일을 목록에서 거르므로(onlyWithImage) 바로 반영된다."
say "단, React Query 24시간 캐시가 있어 기기에서 확인하려면 앱을 지우고 다시 깔아야 한다."
