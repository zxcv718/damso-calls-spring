#!/usr/bin/env bash
#
# side-by-side.sh — 원본 NestJS(ops-api) ↔ Spring 포팅(damso-calls-spring) 동작 동등성 대조
#
# 같은 curl 시퀀스를 두 서버에 그대로 실행하고, 응답을 정규화한 뒤 diff로
# 동작 차이를 드러낸다. "다르다"가 항상 실패는 아니다 — README.md 4절에
# 문서화된 의도적 개선(전이 가드 등)은 KNOWN-DIVERGENCE로 별도 표시한다.
#
# 사용법:
#   ./scripts/side-by-side.sh          API 시퀀스 7단계만 비교
#   ./scripts/side-by-side.sh --db     위 + 최종 DB 행 상태까지 비교 (docker compose 필요)
#   ./scripts/side-by-side.sh -h       도움말
#
# 환경변수 오버라이드:
#   ORIGINAL_BASE_URL   기본 http://localhost:3000  (아래 "알려진 이슈" 참고)
#   PORT_BASE_URL       기본 http://localhost:8080
#   ORIGINAL_DB_COMPOSE_DIR   --db 사용 시 원본 ops-api 레포 경로 (docker-compose.dev.yml 위치). 미설정 시 원본 DB 비교는 스킵됨
#   ORIGINAL_DB_USER / ORIGINAL_DB_NAME   기본 damso / damso
#   PORT_DB_COMPOSE_FILE      기본 <이 레포>/docker-compose.yml
#   PORT_DB_USER / PORT_DB_NAME           기본 damso / damso_calls
#
# 알려진 이슈 (실행 전 확인할 것):
#   ops-api의 .env(PORT=8080)와 docker-compose.dev.yml을 보면 NestJS API(ops-api)는
#   8080에, 프론트엔드(ops-web)가 3000에 매핑돼 있다. 즉 원본 API의 실제 기본 포트는
#   3000이 아니라 8080일 수 있고, 이 경우 포트(8080)와 충돌한다. 원본을 다른 포트로
#   띄우고(예: PORT=3000 npm run start:dev) ORIGINAL_BASE_URL을 맞추거나, 반대로
#   포트 앱을 다른 포트로 띄워야 한다. 이 스크립트는 두 값 모두 환경변수로 열어둔다.

set -euo pipefail

# ---------------------------------------------------------------------------
# 0. 인자 파싱 / 설정
# ---------------------------------------------------------------------------
COMPARE_DB=0
for arg in "$@"; do
  case "$arg" in
    --db) COMPARE_DB=1 ;;
    -h|--help)
      sed -n '1,26p' "$0" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    *)
      echo "알 수 없는 인자: $arg (--db, -h만 지원)" >&2
      exit 1
      ;;
  esac
done

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"

ORIGINAL_BASE_URL="${ORIGINAL_BASE_URL:-http://localhost:3000}"
PORT_BASE_URL="${PORT_BASE_URL:-http://localhost:8080}"

PORT_DB_COMPOSE_FILE="${PORT_DB_COMPOSE_FILE:-$REPO_ROOT/docker-compose.yml}"
PORT_DB_USER="${PORT_DB_USER:-damso}"
PORT_DB_NAME="${PORT_DB_NAME:-damso_calls}"

ORIGINAL_DB_COMPOSE_DIR="${ORIGINAL_DB_COMPOSE_DIR:-}"
ORIGINAL_DB_USER="${ORIGINAL_DB_USER:-damso}"
ORIGINAL_DB_NAME="${ORIGINAL_DB_NAME:-damso}"

# ---------------------------------------------------------------------------
# 색상 (tty일 때만)
# ---------------------------------------------------------------------------
if [[ -t 1 ]]; then
  C_GREEN=$'\033[32m'; C_RED=$'\033[31m'; C_YELLOW=$'\033[33m'; C_BOLD=$'\033[1m'; C_RESET=$'\033[0m'
else
  C_GREEN=""; C_RED=""; C_YELLOW=""; C_BOLD=""; C_RESET=""
fi

# ---------------------------------------------------------------------------
# 1. 필수 도구 확인
# ---------------------------------------------------------------------------
for tool in curl python3; do
  if ! command -v "$tool" >/dev/null 2>&1; then
    echo "필수 도구가 없다: $tool" >&2
    exit 1
  fi
done
if [[ "$COMPARE_DB" -eq 1 ]] && ! command -v docker >/dev/null 2>&1; then
  echo "--db 사용에는 docker가 필요하다" >&2
  exit 1
fi

# ---------------------------------------------------------------------------
# 2. 임시 파일 / 정규화 파이썬 헬퍼
# ---------------------------------------------------------------------------
WORK_DIR="$(mktemp -d)"
trap 'rm -rf "$WORK_DIR"' EXIT

BODY_FILE="$WORK_DIR/body.raw"

# normalize.py: stdin의 JSON을 받아 (1) 키 정렬 (2) id류 필드는 <ID>로,
# timestamp류 필드는 null 여부를 보존한 채 <TS>로, message류 필드는 <MSG>로
# 치환해 diff에 노이즈가 섞이지 않게 한다. JSON이 아니면 원문 그대로 출력한다.
cat > "$WORK_DIR/normalize.py" <<'PY'
import sys, json

def normalize(obj, id_fields, ts_fields, msg_fields):
    if isinstance(obj, dict):
        out = {}
        for k, v in obj.items():
            if k in id_fields:
                out[k] = "<ID>" if v is not None else None
            elif k in ts_fields:
                out[k] = "<TS>" if v is not None else None
            elif k in msg_fields:
                out[k] = "<MSG>" if v is not None else None
            else:
                out[k] = normalize(v, id_fields, ts_fields, msg_fields)
        return out
    if isinstance(obj, list):
        return [normalize(x, id_fields, ts_fields, msg_fields) for x in obj]
    return obj

def main():
    id_fields = set(f for f in sys.argv[1].split(',') if f)
    ts_fields = set(f for f in sys.argv[2].split(',') if f)
    msg_fields = set(f for f in sys.argv[3].split(',') if f)
    raw = sys.stdin.read()
    try:
        obj = json.loads(raw) if raw.strip() else None
    except json.JSONDecodeError:
        print(raw)
        return
    print(json.dumps(normalize(obj, id_fields, ts_fields, msg_fields), sort_keys=True, ensure_ascii=False))

main()
PY

# extract.py: stdin의 JSON에서 점(.)으로 구분된 경로의 값을 꺼낸다. 없으면 빈 문자열.
cat > "$WORK_DIR/extract.py" <<'PY'
import sys, json

def main():
    path = sys.argv[1].split('.')
    raw = sys.stdin.read()
    try:
        cur = json.loads(raw) if raw.strip() else None
    except json.JSONDecodeError:
        print("")
        return
    for p in path:
        if isinstance(cur, dict) and p in cur:
            cur = cur[p]
        else:
            print("")
            return
    if cur is None:
        print("")
    elif isinstance(cur, bool):
        print("true" if cur else "false")  # JSON 표기 유지 — Python의 True/False로 새면 비교가 전부 깨진다
    else:
        print(cur)

main()
PY

normalize_json() {
  # $1=raw json  $2=id_fields(csv)  $3=ts_fields(csv)  $4=msg_fields(csv)
  printf '%s' "$1" | python3 "$WORK_DIR/normalize.py" "$2" "$3" "${4:-}"
}

extract_field() {
  # $1=raw json  $2=dot path
  printf '%s' "$1" | python3 "$WORK_DIR/extract.py" "$2"
}

# ---------------------------------------------------------------------------
# 3. HTTP 호출 헬퍼 — STATUS_/BODY_ 전역 변수에 결과를 담는다
# ---------------------------------------------------------------------------
post() {
  # $1=base_url  $2=path  $3=json body
  local base="$1" path="$2" body="$3"
  local status
  if ! status=$(curl -sS -o "$BODY_FILE" -w '%{http_code}' \
        --connect-timeout 3 --max-time 10 \
        -X POST "${base}${path}" \
        -H 'Content-Type: application/json' -d "$body" 2>"$WORK_DIR/curl.err"); then
    echo "curl 실패: ${base}${path}" >&2
    cat "$WORK_DIR/curl.err" >&2
    return 1
  fi
  LAST_STATUS="$status"
  LAST_BODY="$(cat "$BODY_FILE")"
}

# ---------------------------------------------------------------------------
# 4. Preflight — 두 서버 모두 응답하는지 확인
# ---------------------------------------------------------------------------
check_up() {
  # $1=label  $2=base_url
  if curl -sS -o /dev/null --connect-timeout 3 --max-time 5 "$2" 2>/dev/null; then
    return 0
  fi
  # 루트 경로가 없어 커넥션 자체는 되는데 4xx/5xx로 죽는 서버도 있으니
  # curl 종료 코드(연결 성공 여부)만으로 판단한다. 위에서 이미 성공 처리됐다면
  # 여기 안 옴 — 실패했다면 진짜 연결 불가.
  echo "${C_RED}✗${C_RESET} ${1} (${2}) 에 연결할 수 없다." >&2
  return 1
}

echo "${C_BOLD}== Preflight ==${C_RESET}"
PREFLIGHT_FAILED=0
if ! check_up "원본(ops-api)" "$ORIGINAL_BASE_URL"; then PREFLIGHT_FAILED=1; fi
if ! check_up "포트(damso-calls-spring)" "$PORT_BASE_URL"; then PREFLIGHT_FAILED=1; fi

if [[ "$PREFLIGHT_FAILED" -eq 1 ]]; then
  cat >&2 <<EOF

두 서버가 모두 떠 있어야 대조할 수 있다.
  원본: ${ORIGINAL_BASE_URL}  (오버라이드: ORIGINAL_BASE_URL)
  포트: ${PORT_BASE_URL}  (오버라이드: PORT_BASE_URL)

주의 — ops-api의 .env(PORT=8080)와 docker-compose.dev.yml을 보면 NestJS API는
8080에 매핑되어 있고 3000은 프론트(ops-web)일 가능성이 있다. 원본을 다른 포트로
띄웠다면 ORIGINAL_BASE_URL을 그에 맞게 지정할 것.
EOF
  exit 1
fi
echo "${C_GREEN}✓${C_RESET} 원본, 포트 모두 응답함"
echo

# ---------------------------------------------------------------------------
# 5. 시나리오 상태
# ---------------------------------------------------------------------------
RUN_ID="$(date +%s)-$$-${RANDOM}"
CALLER_IDENTITY="sxs-caller-${RUN_ID}"
CALLEE_IDENTITY="sxs-callee-${RUN_ID}"
ROOM_NAME="room-sxs-${RUN_ID}" # 원본은 room-/call- 접두사로 isScheduledCall을 파생 — 요청 room을 존중하게 함

declare -a STEP_NAMES=()
declare -a STEP_VERDICTS=()
declare -a STEP_NOTES=()
OVERALL_FAIL=0

record() {
  # $1=step name  $2=verdict(PASS|EXPECTED-DIFF|FAIL)  $3=note
  STEP_NAMES+=("$1")
  STEP_VERDICTS+=("$2")
  STEP_NOTES+=("$3")
  if [[ "$2" == "FAIL" ]]; then
    OVERALL_FAIL=1
  fi
}

verdict_color() {
  case "$1" in
    PASS) echo "${C_GREEN}PASS${C_RESET}" ;;
    EXPECTED-DIFF) echo "${C_YELLOW}EXPECTED-DIFF${C_RESET}" ;;
    *) echo "${C_RED}FAIL${C_RESET}" ;;
  esac
}

# 두 사이드에 같은 body로 POST하고 상태코드/정규화 바디를 비교하는 공통 루틴.
# 결과는 CMP_STATUS_MATCH / CMP_BODY_MATCH / CMP_DIFF 전역 변수에 담긴다.
compare_call() {
  # $1=path  $2=orig_body  $3=port_body  $4=id_fields  $5=ts_fields  $6=msg_fields
  local path="$1" orig_body="$2" port_body="$3" id_f="$4" ts_f="$5" msg_f="$6"

  post "$ORIGINAL_BASE_URL" "$path" "$orig_body"
  ORIG_STATUS="$LAST_STATUS"; ORIG_BODY="$LAST_BODY"

  post "$PORT_BASE_URL" "$path" "$port_body"
  PORT_STATUS="$LAST_STATUS"; PORT_BODY="$LAST_BODY"

  ORIG_NORM="$(normalize_json "$ORIG_BODY" "$id_f" "$ts_f" "$msg_f")"
  PORT_NORM="$(normalize_json "$PORT_BODY" "$id_f" "$ts_f" "$msg_f")"

  [[ "$ORIG_STATUS" == "$PORT_STATUS" ]] && CMP_STATUS_MATCH=1 || CMP_STATUS_MATCH=0
  [[ "$ORIG_NORM" == "$PORT_NORM" ]] && CMP_BODY_MATCH=1 || CMP_BODY_MATCH=0

  CMP_DIFF="$(diff <(echo "$ORIG_NORM") <(echo "$PORT_NORM") || true)"
}

print_step_header() {
  echo "${C_BOLD}-- $1 --${C_RESET}"
}

show_diff_if_any() {
  if [[ -n "${CMP_DIFF:-}" ]]; then
    echo "  원본 status=$ORIG_STATUS / 포트 status=$PORT_STATUS"
    echo "  diff (< 원본 / > 포트):"
    echo "$CMP_DIFF" | sed 's/^/    /'
  fi
}

# ---------------------------------------------------------------------------
# 6. 시나리오 1~7단계
# ---------------------------------------------------------------------------

# [1] invite (신규)
print_step_header "1. invite (신규 통화)"
INVITE_BODY=$(printf '{"callerIdentity":"%s","callerName":"김보호","calleeIdentity":"%s","roomName":"%s"}' \
  "$CALLER_IDENTITY" "$CALLEE_IDENTITY" "$ROOM_NAME")
compare_call "/v1/calls/invite" "$INVITE_BODY" "$INVITE_BODY" "callId" "" ""
CALL_ID_ORIG="$(extract_field "$ORIG_BODY" "callId")"
CALL_ID_PORT="$(extract_field "$PORT_BODY" "callId")"
DEDUPED_ORIG_1="$(extract_field "$ORIG_BODY" "deduped")"
DEDUPED_PORT_1="$(extract_field "$PORT_BODY" "deduped")"

if [[ "$CMP_STATUS_MATCH" -eq 1 && "$CMP_BODY_MATCH" -eq 1 \
      && -n "$CALL_ID_ORIG" && -n "$CALL_ID_PORT" \
      && "$DEDUPED_ORIG_1" == "false" && "$DEDUPED_PORT_1" == "false" ]]; then
  record "1. invite(신규)" "PASS" ""
  echo "  ${C_GREEN}PASS${C_RESET} callId 발급, deduped=false 양쪽 일치"
else
  record "1. invite(신규)" "FAIL" "callId 발급/deduped 불일치"
  echo "  ${C_RED}FAIL${C_RESET}"
  show_diff_if_any
fi
echo

# [2] invite (같은 callee+room 재발신) → deduped=true, 같은 callId
print_step_header "2. invite 재발신 (30초 내 dedup)"
compare_call "/v1/calls/invite" "$INVITE_BODY" "$INVITE_BODY" "callId" "" ""
CALL_ID_ORIG_2="$(extract_field "$ORIG_BODY" "callId")"
CALL_ID_PORT_2="$(extract_field "$PORT_BODY" "callId")"
DEDUPED_ORIG_2="$(extract_field "$ORIG_BODY" "deduped")"
DEDUPED_PORT_2="$(extract_field "$PORT_BODY" "deduped")"

SELF_CONSISTENT=1
[[ "$CALL_ID_ORIG_2" == "$CALL_ID_ORIG" ]] || SELF_CONSISTENT=0
[[ "$CALL_ID_PORT_2" == "$CALL_ID_PORT" ]] || SELF_CONSISTENT=0

if [[ "$CMP_STATUS_MATCH" -eq 1 && "$CMP_BODY_MATCH" -eq 1 && "$SELF_CONSISTENT" -eq 1 \
      && "$DEDUPED_ORIG_2" == "true" && "$DEDUPED_PORT_2" == "true" ]]; then
  record "2. invite 재발신(dedup)" "PASS" ""
  echo "  ${C_GREEN}PASS${C_RESET} deduped=true, 동일 callId로 수렴 (양쪽)"
else
  record "2. invite 재발신(dedup)" "FAIL" "dedup 판정 또는 callId 일관성 불일치"
  echo "  ${C_RED}FAIL${C_RESET} (자기 일관성: $SELF_CONSISTENT)"
  show_diff_if_any
fi
echo

# [3] answer
print_step_header "3. answer (RINGING → ANSWERED)"
ANSWER_BODY_ORIG=$(printf '{"callId":"%s"}' "$CALL_ID_ORIG")
ANSWER_BODY_PORT=$(printf '{"callId":"%s"}' "$CALL_ID_PORT")
compare_call "/v1/calls/answer" "$ANSWER_BODY_ORIG" "$ANSWER_BODY_PORT" "id" "created_at,answered_at,ended_at" ""
STATE_ORIG_3="$(extract_field "$ORIG_BODY" "state")"
STATE_PORT_3="$(extract_field "$PORT_BODY" "state")"

if [[ "$CMP_STATUS_MATCH" -eq 1 && "$CMP_BODY_MATCH" -eq 1 \
      && "$STATE_ORIG_3" == "answered" && "$STATE_PORT_3" == "answered" ]]; then
  record "3. answer" "PASS" ""
  echo "  ${C_GREEN}PASS${C_RESET} state=answered, answered_at 존재 (양쪽)"
else
  record "3. answer" "FAIL" "상태 전이 불일치"
  echo "  ${C_RED}FAIL${C_RESET}"
  show_diff_if_any
fi
echo

# [4] answer 재호출 — KNOWN DIVERGENCE (README §3: 원본은 전이 가드가 없어 200 가능성, 포트는 409)
print_step_header "4. answer 재호출 (KNOWN-DIVERGENCE 후보 — README §3 '원본 대비 개선')"
compare_call "/v1/calls/answer" "$ANSWER_BODY_ORIG" "$ANSWER_BODY_PORT" "callId,id" "created_at,answered_at,ended_at" "message"
PORT_CODE_4="$(extract_field "$PORT_BODY" "code")"

if [[ "$CMP_STATUS_MATCH" -eq 1 && "$ORIG_STATUS" == "409" ]]; then
  # 원본도 가드성 409를 냈을 때만 "차이 없음" — PASS
  record "4. answer 재호출" "PASS" "양쪽 status 409 일치"
  echo "  ${C_GREEN}PASS${C_RESET} 양쪽 status=409 로 일치 (예상했던 차이가 실제로는 없음)"
elif [[ "$CMP_STATUS_MATCH" -eq 1 ]]; then
  # 200/200 일치는 성공이 아니라 포트의 전이 가드(의도적 개선)가 사라진 회귀다
  record "4. answer 재호출" "FAIL" "양쪽 status=$ORIG_STATUS 일치 — 포트 전이 가드 부재 의심"
  echo "  ${C_RED}FAIL${C_RESET} 양쪽 status=$ORIG_STATUS 일치 — 포트의 409 가드(README §3 개선)가 동작하지 않음"
  show_diff_if_any
elif [[ "$PORT_STATUS" == "409" && "$PORT_CODE_4" == "INVALID_CALL_STATE" ]]; then
  record "4. answer 재호출" "EXPECTED-DIFF" "포트=409 INVALID_CALL_STATE(설계 가드) / 원본=${ORIG_STATUS}(가드 없음, 포팅 개선)"
  echo "  ${C_YELLOW}EXPECTED-DIFF${C_RESET} 포트=409 INVALID_CALL_STATE(설계 가드) / 원본 status=$ORIG_STATUS (가드 없음 — 의도된 개선, README §3)"
else
  record "4. answer 재호출" "FAIL" "포트가 예상한 409 INVALID_CALL_STATE가 아님"
  echo "  ${C_RED}FAIL${C_RESET} 포트 응답이 예상 밖이다 (409 INVALID_CALL_STATE 아님)"
  show_diff_if_any
fi
echo

# [5] rtc token — 통화 중(answered)이므로 양쪽 409 CALL_ALREADY_ACTIVE 기대
print_step_header "5. rtc/token (통화 중 — 1인 1통화 게이트)"
# voipToken을 실어 원본이 iOS 경로(isIosUser)로 어드미션 게이트를 태우게 한다 — 포트는 미지 필드 무시
RTC_BODY=$(printf '{"identity":"%s","roomName":"%s","voipToken":"sxs-voip-%s"}' "$CALLEE_IDENTITY" "$ROOM_NAME" "$RUN_ID")
compare_call "/v1/rtc/token" "$RTC_BODY" "$RTC_BODY" "" "" "message"
ORIG_CODE_5="$(extract_field "$ORIG_BODY" "error.code")"
PORT_CODE_5="$(extract_field "$PORT_BODY" "error.code")"

if [[ "$CMP_STATUS_MATCH" -eq 1 && "$CMP_BODY_MATCH" -eq 1 \
      && "$ORIG_STATUS" == "409" && "$ORIG_CODE_5" == "CALL_ALREADY_ACTIVE" && "$PORT_CODE_5" == "CALL_ALREADY_ACTIVE" ]]; then
  record "5. rtc/token(통화 중)" "PASS" ""
  echo "  ${C_GREEN}PASS${C_RESET} 양쪽 409 CALL_ALREADY_ACTIVE"
else
  record "5. rtc/token(통화 중)" "FAIL" "어드미션 게이트 판정 불일치"
  echo "  ${C_RED}FAIL${C_RESET}"
  show_diff_if_any
fi
echo

# [6] end
print_step_header "6. end (ANSWERED → ENDED)"
END_BODY_ORIG=$(printf '{"callId":"%s"}' "$CALL_ID_ORIG")
END_BODY_PORT=$(printf '{"callId":"%s"}' "$CALL_ID_PORT")
compare_call "/v1/calls/end" "$END_BODY_ORIG" "$END_BODY_PORT" "id" "created_at,answered_at,ended_at" ""
STATE_ORIG_6="$(extract_field "$ORIG_BODY" "state")"
STATE_PORT_6="$(extract_field "$PORT_BODY" "state")"

if [[ "$CMP_STATUS_MATCH" -eq 1 && "$CMP_BODY_MATCH" -eq 1 \
      && "$STATE_ORIG_6" == "ended" && "$STATE_PORT_6" == "ended" ]]; then
  record "6. end" "PASS" ""
  echo "  ${C_GREEN}PASS${C_RESET} state=ended, ended_at 존재 (양쪽)"
else
  record "6. end" "FAIL" "종료 전이 불일치"
  echo "  ${C_RED}FAIL${C_RESET}"
  show_diff_if_any
fi
echo

# [7] rtc token 재호출 — 통화 종료됐으므로 양쪽 200 발급 기대
print_step_header "7. rtc/token 재호출 (종료 후 — 정상 발급)"
compare_call "/v1/rtc/token" "$RTC_BODY" "$RTC_BODY" "token" "" ""

ORIG_ROOM_7="$(extract_field "$ORIG_BODY" "roomName")"
PORT_ROOM_7="$(extract_field "$PORT_BODY" "roomName")"
ORIG_TOKEN_7="$(extract_field "$ORIG_BODY" "token")"
PORT_TOKEN_7="$(extract_field "$PORT_BODY" "token")"

if [[ "$CMP_STATUS_MATCH" -eq 1 && "$CMP_BODY_MATCH" -eq 1 ]]; then
  record "7. rtc/token(종료 후)" "PASS" ""
  echo "  ${C_GREEN}PASS${C_RESET} 양쪽 발급 성공, 정규화 후 바디 일치"
elif [[ "$CMP_STATUS_MATCH" -eq 1 && "$ORIG_ROOM_7" == "$PORT_ROOM_7" && -n "$ORIG_TOKEN_7" && -n "$PORT_TOKEN_7" ]]; then
  # 원본은 LiveKit 필드(expiresAt·livekitUrl·role 등)를 포함 — LiveKit은 포팅 범위에서 절단된 면(README §1)
  record "7. rtc/token(종료 후)" "EXPECTED-DIFF" "양쪽 발급 성공 — 필드 집합 차이는 LiveKit 절단면"
  echo "  ${C_YELLOW}EXPECTED-DIFF${C_RESET} 양쪽 토큰 발급·roomName 일치. 원본만 LiveKit 필드 포함 (범위 절단면, README §1)"
else
  record "7. rtc/token(종료 후)" "FAIL" "종료 후 재발급 실패"
  echo "  ${C_RED}FAIL${C_RESET}"
  show_diff_if_any
fi
echo

# ---------------------------------------------------------------------------
# 7. (선택) DB 상태 비교 — --db
# ---------------------------------------------------------------------------
if [[ "$COMPARE_DB" -eq 1 ]]; then
  echo "${C_BOLD}== DB 상태 비교 (--db) ==${C_RESET}"

  # 포트 DB: 이 레포의 docker-compose.yml, PK 컬럼명은 id
  PORT_ROW="$(docker compose -f "$PORT_DB_COMPOSE_FILE" exec -T db \
    psql -U "$PORT_DB_USER" -d "$PORT_DB_NAME" -t -A -F'|' \
    -c "select lower(state), (answered_at is not null), (ended_at is not null) from calls where id = '${CALL_ID_PORT}'" \
    2>"$WORK_DIR/db_port.err" || true)"

  if [[ -z "$PORT_ROW" ]]; then
    echo "  ${C_RED}FAIL${C_RESET} 포트 DB 조회 실패 (docker compose exec 확인 필요)"
    cat "$WORK_DIR/db_port.err" >&2
    record "DB: 포트 조회" "FAIL" "docker compose exec 실패"
  else
    echo "  포트   calls row: state|answered_at_존재|ended_at_존재 = $PORT_ROW"
  fi

  if [[ -z "$ORIGINAL_DB_COMPOSE_DIR" ]]; then
    echo "  ${C_YELLOW}SKIP${C_RESET} 원본 DB 조회 — ORIGINAL_DB_COMPOSE_DIR 미설정"
    record "DB: 원본 조회" "EXPECTED-DIFF" "ORIGINAL_DB_COMPOSE_DIR 미설정으로 스킵"
  else
    # 원본 DB: ops-api 레포의 docker-compose.dev.yml, PK 컬럼명은 call_id
    ORIG_ROW="$(cd "$ORIGINAL_DB_COMPOSE_DIR" && docker compose -f docker-compose.dev.yml exec -T db \
      psql -U "$ORIGINAL_DB_USER" -d "$ORIGINAL_DB_NAME" -t -A -F'|' \
      -c "select lower(state), (answered_at is not null), (ended_at is not null) from calls where call_id = '${CALL_ID_ORIG}'" \
      2>"$WORK_DIR/db_orig.err" || true)"

    if [[ -z "$ORIG_ROW" ]]; then
      echo "  ${C_RED}FAIL${C_RESET} 원본 DB 조회 실패"
      cat "$WORK_DIR/db_orig.err" >&2
      record "DB: 원본 조회" "FAIL" "docker compose exec 실패"
    else
      echo "  원본   calls row: state|answered_at_존재|ended_at_존재 = $ORIG_ROW"
      if [[ -n "$PORT_ROW" && "$ORIG_ROW" == "$PORT_ROW" ]]; then
        record "DB: 원본↔포트 상태 일치" "PASS" ""
        echo "  ${C_GREEN}PASS${C_RESET} DB 원시 상태(state 대소문자 정규화 후) 일치"
      else
        record "DB: 원본↔포트 상태 일치" "FAIL" "DB 행 상태 불일치"
        echo "  ${C_RED}FAIL${C_RESET} DB 행 상태 불일치 (원본=$ORIG_ROW / 포트=$PORT_ROW)"
      fi
    fi
  fi
  echo
fi

# ---------------------------------------------------------------------------
# 8. 요약 표
# ---------------------------------------------------------------------------
echo "${C_BOLD}== 요약 ==${C_RESET}"
printf '%-32s %-16s %s\n' "STEP" "VERDICT" "NOTE"
printf '%-32s %-16s %s\n' "--------------------------------" "----------------" "----------------------------------------"
for i in "${!STEP_NAMES[@]}"; do
  v="${STEP_VERDICTS[$i]}"
  printf '%-32s %-16b %s\n' "${STEP_NAMES[$i]}" "$(verdict_color "$v")" "${STEP_NOTES[$i]}"
done
echo

if [[ "$OVERALL_FAIL" -eq 1 ]]; then
  echo "${C_RED}${C_BOLD}FAIL${C_RESET} — 예상치 못한 동작 차이가 있다 (표의 FAIL 행 참고)"
  exit 1
else
  echo "${C_GREEN}${C_BOLD}OK${C_RESET} — 모든 단계 PASS 또는 문서화된 EXPECTED-DIFF"
  exit 0
fi
