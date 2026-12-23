#!/usr/bin/env bash
# Logs in as the demo users and walks through the API: open, deposit, transfer, review.
# Needs curl and jq, and the stack from "docker compose up --build".
set -euo pipefail

API=${API:-http://localhost:8080}
AUTH=${AUTH:-http://localhost:8180/realms/ledger}

wait_for() {
  curl --fail --silent --show-error --output /dev/null \
    --retry 45 --retry-delay 2 --retry-all-errors "$1"
}

login() {
  curl --fail --silent --show-error "$AUTH/protocol/openid-connect/token" \
    -d grant_type=password -d client_id=ledger-cli -d "username=$1" -d password=demo | jq -r .access_token
}

# call <expected status> <token> <method> <path> [json]: prints the response body
call() {
  local response status
  response=$(curl --silent --show-error --write-out '\n%{http_code}' -X "$3" "$API$4" \
    ${2:+-H "Authorization: Bearer $2"} -H "Idempotency-Key: $(uuidgen)" \
    -H 'Content-Type: application/json' ${5:+-d "$5"})
  status=${response##*$'\n'}
  echo "$3 $4 -> $status" >&2
  if [ "$status" != "$1" ]; then
    echo "expected $1, got: ${response%$'\n'*}" >&2
    return 1
  fi
  printf '%s' "${response%$'\n'*}"
}

wait_for "$API/actuator/health"
wait_for "$AUTH/.well-known/openid-configuration"

ada=$(login ada)
ben=$(login ben)
tom=$(login tom)
rita=$(login rita)
omar=$(login omar)

from=$(call 201 "$ada" POST /api/v1/accounts '{"ownerName": "Ada", "currency": "EUR"}' | jq -r .id)
to=$(call 201 "$omar" POST /api/v1/accounts '{"ownerName": "Omar", "currency": "EUR"}' | jq -r .id)

call 401 "" GET "/api/v1/accounts/$from" >/dev/null
call 403 "$ada" POST "/api/v1/accounts/$from/deposits" '{"amountMinor": 500000}' >/dev/null
call 404 "$ben" GET "/api/v1/accounts/$from" >/dev/null
call 201 "$tom" POST "/api/v1/accounts/$from/deposits" '{"amountMinor": 500000}' >/dev/null

# 1000.00 EUR to a new account is held for a review.
held=$(call 201 "$ada" POST /api/v1/transfers \
  "{\"fromAccountId\": \"$from\", \"toAccountId\": \"$to\", \"amountMinor\": 100000, \"currency\": \"EUR\"}")
[ "$(jq -r .status <<<"$held")" = HELD ]
id=$(jq -r .id <<<"$held")

# Omar is a reviewer too, but the money goes to him.
call 403 "$omar" POST "/api/v1/reviews/$id/approve" >/dev/null
call 200 "$rita" POST "/api/v1/reviews/$id/approve" >/dev/null

balance=$(call 200 "$omar" GET "/api/v1/accounts/$to" | jq -r .balanceMinor)
[ "$balance" = 100000 ]
echo "Smoke test passed"
