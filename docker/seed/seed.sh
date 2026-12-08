#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
COOKIES="$(mktemp)"
trap 'rm -f "$COOKIES"' EXIT

extract_id() {
  grep -o '"id"[[:space:]]*:[[:space:]]*[0-9][0-9]*' | head -n 1 | sed 's/[^0-9]//g'
}

post_json() {
  local url="$1"
  local body="$2"
  local extra_flags=("${@:3}")
  local tmp_resp
  tmp_resp="$(mktemp)"

  local http_code
  http_code=$(curl -sS -o "$tmp_resp" -w "%{http_code}" "${extra_flags[@]}" \
    -X POST "$url" \
    -H "Content-Type: application/json; charset=utf-8" \
    -d "$body")

  if [[ "$http_code" -lt 200 || "$http_code" -ge 300 ]]; then
    echo "ERROR: POST $url returned HTTP $http_code" >&2
    cat "$tmp_resp" >&2
    echo "" >&2
    rm -f "$tmp_resp"
    exit 1
  fi

  cat "$tmp_resp"
  rm -f "$tmp_resp"
}

echo "==> 1. Registering & promoting admin user"
curl -sS -X POST "$BASE_URL/auth/register" \
  -H "Content-Type: application/json; charset=utf-8" \
  -d '{"username":"admin","email":"admin@ticketplatform.dev","password":"Admin1234!"}' > /dev/null || true

docker exec ticket-postgres psql -U postgres -d auth_db \
  -c "UPDATE users SET role = 'ROLE_ADMIN' WHERE username = 'admin';" > /dev/null

echo "==> 2. Logging in as admin via Gateway"
post_json "$BASE_URL/auth/login" \
  '{"login":"admin","password":"Admin1234!"}' \
  -c "$COOKIES" > /dev/null

echo "==> 3. Creating organization, city, venue, and 5x8 hall"
ORG_ID=$(post_json "$BASE_URL/organizations" \
  '{"name":"Cinema Star","description":"Federal cinema network"}' \
  -b "$COOKIES" | extract_id)

CITY_ID=$(post_json "$BASE_URL/cities" \
  '{"name":"Moscow","timezone":"Europe/Moscow"}' \
  -b "$COOKIES" | extract_id)

VENUE_ID=$(post_json "$BASE_URL/venues" \
  "{\"name\":\"Cinema Star Central\",\"cityId\":$CITY_ID,\"organizationId\":$ORG_ID}" \
  -b "$COOKIES" | extract_id)

HALL_ID=$(post_json "$BASE_URL/halls" \
  "{\"name\":\"Hall 1 IMAX\",\"venueId\":$VENUE_ID,\"seatMap\":{\"rowCount\":5,\"seatCount\":8,\"rowTypes\":{\"5-1\":\"VIP\",\"5-2\":\"VIP\",\"5-3\":\"VIP\",\"5-4\":\"VIP\",\"5-5\":\"VIP\",\"5-6\":\"VIP\",\"5-7\":\"VIP\",\"5-8\":\"VIP\"}}}" \
  -b "$COOKIES" | extract_id)

echo "==> 4. Waiting 2s for RabbitMQ infrastructure snapshots -> event_db"
sleep 2

echo "==> 5. Creating event and open session"
EVENT_ID=$(post_json "$BASE_URL/events" \
  '{"title":"Interstellar","description":"Sci-fi epic by Christopher Nolan","duration":169,"category":"Sci-Fi","ageLimit":12,"organizer":"Cinema Star","releaseDate":"2026-01-01"}' \
  -b "$COOKIES" | extract_id)

NOW_UTC=$(date -u +"%Y-%m-%dT%H:%M:%SZ")
SESSION_START=$(date -u -d "+1 day" +"%Y-%m-%dT%H:%M:%SZ" 2>/dev/null || date -u -v+1d +"%Y-%m-%dT%H:%M:%SZ")
SESSION_END=$(date -u -d "+1 day +3 hours" +"%Y-%m-%dT%H:%M:%SZ" 2>/dev/null || date -u -v+1d -v+3H +"%Y-%m-%dT%H:%M:%SZ")

SESSION_ID=$(post_json "$BASE_URL/event/sessions" \
  "{\"eventId\":$EVENT_ID,\"hallId\":$HALL_ID,\"eventStatus\":\"SCHEDULED\",\"salesTimeRange\":{\"from\":\"$NOW_UTC\",\"to\":\"$SESSION_START\"},\"sessionTimeRange\":{\"from\":\"$SESSION_START\",\"to\":\"$SESSION_END\"}}" \
  -b "$COOKIES" | extract_id)

echo "==> 6. Generating 40 tickets for session $SESSION_ID"
post_json "$BASE_URL/tickets/sessions/$SESSION_ID/generate" \
  '{"basePrice":450.00,"surcharges":{"VIP":300.00,"COMFORT":150.00}}' \
  -b "$COOKIES" > /dev/null

echo "==> 7. Creating manager, cashier (with scopes), and demo client"
MANAGER_ID=$(post_json "$BASE_URL/users" \
  '{"username":"manager","email":"manager@ticketplatform.dev","password":"Manager1234!","role":"ROLE_STAFF","userStatus":"ACTIVE"}' \
  -b "$COOKIES" | extract_id)

post_json "$BASE_URL/users/$MANAGER_ID/scopes" \
  "{\"organizationId\":$ORG_ID,\"scopedRole\":\"MANAGER\"}" \
  -b "$COOKIES" > /dev/null

CASHIER_ID=$(post_json "$BASE_URL/users" \
  '{"username":"cashier","email":"cashier@ticketplatform.dev","password":"Cashier1234!","role":"ROLE_STAFF","userStatus":"ACTIVE"}' \
  -b "$COOKIES" | extract_id)

post_json "$BASE_URL/users/$CASHIER_ID/scopes" \
  "{\"organizationId\":$ORG_ID,\"venueId\":$VENUE_ID,\"scopedRole\":\"CASHIER\"}" \
  -b "$COOKIES" > /dev/null

post_json "$BASE_URL/auth/register" \
  '{"username":"client","email":"client@ticketplatform.dev","password":"Client1234!"}' > /dev/null

echo "Done! Seeded org=$ORG_ID, city=$CITY_ID, venue=$VENUE_ID, hall=$HALL_ID, event=$EVENT_ID, session=$SESSION_ID."
echo "Users: admin/Admin1234!, manager/Manager1234!, cashier/Cashier1234!, client/Client1234!"