#!/bin/bash
# Fixes sign-in spinning forever when the phone is already connected to the facility. Run from ~/SamilliMed.
set -e
python3 - <<'P'
p='app/src/main/java/org/samillimed/app/ui/auth/LoginScreen.kt'
s=open(p).read()
a='            if (same) { facilityName = entry.name; step = STEP_PASSWORD; autoSignIn = true }\n'
b='            if (same) { loading = false; facilityName = entry.name; step = STEP_PASSWORD; autoSignIn = true }\n'
if b in s:
    print("already fixed")
else:
    assert s.count(a)==1, "LoginScreen: anchor"
    s=s.replace(a,b,1); open(p,'w').write(s); print("ok")
P
echo "Done. Next: git status --short, then commit and push."
