#!/bin/bash
# After signing out, the app opens with its default look, not the last facility's name and logo.
# Run from ~/SamilliMed.
set -e
python3 - <<'P'
p='app/src/main/java/org/samillimed/app/MainActivity.kt'
s=open(p).read()
if 'brand_cache' not in s:
    a='        Brand.loadCached(applicationContext)\n'
    assert s.count(a)==1, "MainActivity: loadCached anchor"
    s=s.replace(a,'        // Only a signed-in person sees a facility\'s name and logo. Otherwise the app shows its own look.\n        if (org.samillimed.app.data.facility.FacilityScope.auth().currentUser != null) Brand.loadCached(applicationContext)\n',1)
    a='            val auth = rememberAuthController()\n'
    assert s.count(a)==1, "MainActivity: auth anchor"
    s=s.replace(a,a+'''
            // Signing out forgets the facility's branding, here and on the phone, until the next sign-in.
            LaunchedEffect(auth.isSignedIn) {
                if (!auth.isSignedIn) {
                    Brand.name = ""; Brand.primaryHex = ""; Brand.accentHex = ""
                    Brand.poBox = ""; Brand.street = ""; Brand.email = ""; Brand.phone = ""
                    Brand.logo = null
                    applicationContext.getSharedPreferences("brand_cache", android.content.Context.MODE_PRIVATE).edit().clear().apply()
                }
            }
''',1)
    open(p,'w').write(s)
print("ok")
P
echo "Done. Next: git status --short, then commit and push."
