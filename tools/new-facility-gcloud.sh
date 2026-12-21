#!/usr/bin/env bash
# Creates a facility on its own Firebase project using only Cloud Shell's own Google sign-in.
# No Firebase CLI login needed. Run in Cloud Shell (shell.cloud.google.com):
#   bash tools/new-facility-gcloud.sh
set -uo pipefail
cd "$(dirname "$0")/.."

PACKAGE="org.samillimed.app"
REGION="africa-south1"
FACILITY_ID="main"
PROJECT="${1:-}"   # optional: an existing project to continue on
die() { echo; echo "STOPPED: $1"; echo "Project so far: ${PROJECT:-none yet}"; exit 1; }
for t in gcloud jq curl openssl base64; do command -v "$t" >/dev/null 2>&1 || die "$t is not installed."; done

read -r -p "Facility name (for example Kilimani Pharmacy): " NAME
read -r -p "Facility administrator's full name: " ADMIN_NAME
read -r -p "Facility administrator's email: " EMAIL
EMAIL=$(echo "$EMAIL" | tr '[:upper:]' '[:lower:]' | tr -d ' ')
{ [ -n "$NAME" ] && [ -n "$ADMIN_NAME" ] && [[ "$EMAIL" == *@*.* ]]; } || die "Name, administrator and a valid email are all required."
SLUG=$(echo "$NAME" | tr '[:upper:]' '[:lower:]' | sed 's/[^a-z0-9]/-/g; s/--*/-/g; s/^-//; s/-$//' | cut -c1-14 | sed 's/-$//')
[ -n "$SLUG" ] || SLUG="facility"
[ -n "$PROJECT" ] || PROJECT="sm-${SLUG}-$(openssl rand -hex 2)"
PASSWORD=$(openssl rand -base64 12 | tr -dc 'A-Za-z0-9' | cut -c1-10)
echo "Project ID will be: $PROJECT"

# Every call uses a fresh token and bills quota to the new project.
api() {
  # New projects take a few minutes to apply the owner's permissions, so wait and retry on that one error.
  local tok out n=0; tok=$(gcloud auth print-access-token) || die "gcloud is not signed in."
  while :; do
    out=$(curl -sS -H "Authorization: Bearer $tok" -H "X-Goog-User-Project: $PROJECT" -H "Content-Type: application/json" "$@")
    if echo "$out" | grep -q 'PERMISSION_DENIED' && echo "$out" | grep -qi 'serviceusage\|required permission to use project' && [ $n -lt 24 ]; then
      n=$((n+1)); [ $n -eq 1 ] && echo "  waiting for the new project's permissions to apply (up to 4 minutes)..." >&2
      sleep 10; continue
    fi
    echo "$out"; return 0
  done
}
fail_on_error() { # $1 = response, $2 = what we were doing
  if echo "$1" | jq -e '.error' >/dev/null 2>&1; then
    echo "$1" | jq -r '.error | "\(.code) \(.status): \(.message)"' | head -c 600; echo
    die "$2"
  fi
}
wait_op() { # $1 = full operation URL; waits up to ~3 minutes, prints the final JSON
  local i r
  for i in $(seq 1 36); do
    r=$(api "$1")
    if [ "$(echo "$r" | jq -r '.done // false')" = "true" ]; then echo "$r"; return 0; fi
    sleep 5
  done
  echo "$r"; return 1
}

echo; echo "1/8  Creating the Google Cloud project..."
if gcloud projects describe "$PROJECT" >/dev/null 2>&1; then echo "  (project already exists, continuing on it)"; else
gcloud projects create "$PROJECT" --name="$NAME" --quiet || die "Could not create the project (project limit reached, or the name is taken)."
fi
# gcloud's quota project must exist before API calls bill to it.
gcloud config set project "$PROJECT" --quiet >/dev/null 2>&1

echo; echo "2/8  Switching on the services (can take a minute)..."
gcloud services enable firebase.googleapis.com firestore.googleapis.com identitytoolkit.googleapis.com \
  firebaserules.googleapis.com serviceusage.googleapis.com apikeys.googleapis.com --project "$PROJECT" \
  || die "Could not switch on the services. If the message above mentions billing, tell the app owner."

echo; echo "3/8  Making it a Firebase project..."
R=$(api -X POST "https://firebase.googleapis.com/v1beta1/projects/$PROJECT:addFirebase" -d '{}')
fail_on_error "$R" "Could not add Firebase to the project."
OP=$(echo "$R" | jq -r '.name')
R=$(wait_op "https://firebase.googleapis.com/v1/$OP") || die "Adding Firebase took too long."
fail_on_error "$R" "Adding Firebase failed."

echo; echo "4/8  Registering the Android app..."
R=$(api -X POST "https://firebase.googleapis.com/v1beta1/projects/$PROJECT/androidApps" \
  -d "$(jq -n --arg p "$PACKAGE" '{packageName:$p,displayName:"SamilliMed"}')")
fail_on_error "$R" "Could not register the Android app."
OP=$(echo "$R" | jq -r '.name')
R=$(wait_op "https://firebase.googleapis.com/v1/$OP") || die "Registering the app took too long."
fail_on_error "$R" "Registering the app failed."
APP_ID=$(echo "$R" | jq -r '.response.appId // empty')
[ -n "$APP_ID" ] || die "Could not read the app ID."
API_KEY=""
for i in 1 2 3 4 5 6; do
  R=$(api "https://firebase.googleapis.com/v1beta1/projects/$PROJECT/androidApps/$APP_ID/config")
  API_KEY=$(echo "$R" | jq -r '.configFileContents // empty' | base64 -d 2>/dev/null | jq -r '.client[0].api_key[0].current_key // empty')
  [ -n "$API_KEY" ] && break
  sleep 5
done
[ -n "$API_KEY" ] || die "Could not read the app's API key."

echo; echo "5/8  Creating the database in $REGION..."
gcloud firestore databases create --location="$REGION" --project "$PROJECT" --quiet || die "Could not create the database."

echo; echo "6/8  Publishing the rules and the index..."
RULES=$(jq -n --rawfile c firestore.rules '{source:{files:[{name:"firestore.rules",content:$c}]}}')
R=$(api -X POST "https://firebaserules.googleapis.com/v1/projects/$PROJECT/rulesets" -d "$RULES")
fail_on_error "$R" "The rules were refused."
RS=$(echo "$R" | jq -r '.name')
REL="projects/$PROJECT/releases/cloud.firestore"
R=$(api -X POST "https://firebaserules.googleapis.com/v1/projects/$PROJECT/releases" \
  -d "$(jq -n --arg n "$REL" --arg r "$RS" '{name:$n,rulesetName:$r}')")
if echo "$R" | jq -e '.error' >/dev/null 2>&1; then
  R=$(api -X PATCH "https://firebaserules.googleapis.com/v1/$REL" \
    -d "$(jq -n --arg n "$REL" --arg r "$RS" '{release:{name:$n,rulesetName:$r}}')")
  fail_on_error "$R" "The rules could not be published."
fi
jq -c '.indexes[]' firestore.indexes.json | while read -r IDX; do
  G=$(echo "$IDX" | jq -r '.collectionGroup')
  BODY=$(echo "$IDX" | jq '{queryScope:.queryScope,fields:.fields}')
  R=$(api -X POST "https://firestore.googleapis.com/v1/projects/$PROJECT/databases/(default)/collectionGroups/$G/indexes" -d "$BODY")
  echo "$R" | jq -e '.error' >/dev/null 2>&1 && echo "  (index for $G: $(echo "$R" | jq -r '.error.message' | head -c 160))"
done

echo; echo "7/8  Turning on email sign-in..."
R=$(api -X POST "https://identitytoolkit.googleapis.com/v2/projects/$PROJECT/identityPlatform:initializeAuth" -d '{}')
echo "  initializeAuth said: $(echo "$R" | head -c 500)"
sleep 8
R=$(api -X PATCH "https://identitytoolkit.googleapis.com/admin/v2/projects/$PROJECT/config?updateMask=signIn.email,client.permissions" \
  -d '{"signIn":{"email":{"enabled":true,"passwordRequired":true}},"client":{"permissions":{"disabledUserSignup":false}}}')
if echo "$R" | jq -e '.error' >/dev/null 2>&1; then
  echo "$R" | jq -r '.error.message' | head -c 300; echo
  echo "Email sign-in could not be switched on automatically. Do this by hand:"
  echo "Firebase console > $PROJECT > Authentication > Get started > Email/Password > Enable > Save,"
  echo "then Settings > User actions > Enable create (sign-up) > Save."
  read -r -p "Press Enter when done... " _
fi

echo; echo "8/8  Creating the administrator and the facility records..."
R=$(api -X POST "https://identitytoolkit.googleapis.com/v1/projects/$PROJECT/accounts" \
  -d "$(jq -n --arg e "$EMAIL" --arg p "$PASSWORD" --arg n "$ADMIN_NAME" '{email:$e,password:$p,displayName:$n}')")
USER_ID=$(echo "$R" | jq -r '.localId // empty')
[ -n "$USER_ID" ] || { echo "$R" | head -c 400; die "Could not create the administrator account."; }
fs() { api -X PATCH "https://firestore.googleapis.com/v1/projects/$PROJECT/databases/(default)/documents/$1" -d "$2" >/dev/null; }
fs "facilities/$FACILITY_ID" "$(jq -n --arg n "$NAME" '{fields:{name:{stringValue:$n},status:{stringValue:"active"}}}')"
fs "users/$USER_ID" "$(jq -n --arg e "$EMAIL" --arg n "$ADMIN_NAME" --arg f "$FACILITY_ID" \
  '{fields:{email:{stringValue:$e},name:{stringValue:$n},facilityId:{stringValue:$f},role:{stringValue:"admin"},active:{booleanValue:true}}}')"

echo
echo "=============================================================="
echo " FACILITY READY: $NAME"
echo "=============================================================="
echo " Setup code (paste it on the facility's phone, 'Set up a facility'):"
echo
echo "   $PROJECT|$APP_ID|$API_KEY"
echo
echo " Administrator sign-in:  $EMAIL"
echo " Temporary password:     $PASSWORD"
echo "=============================================================="
