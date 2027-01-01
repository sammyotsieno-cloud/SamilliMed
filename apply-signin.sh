#!/bin/bash
# Faster sign-in, and the facility logo fix. Run from ~/SamilliMed after extracting.
set -e
python3 - <<'P'
b='app/src/main/java/org/samillimed/app/'
p=b+'data/branding/Brand.kt'
s=open(p).read()
if 'fun clear(' not in s:
    a='    fun update(context: Context, doc: BrandDoc) {\n'
    assert s.count(a)==1, "Brand: update anchor"
    s=s.replace(a,'''    /** Forgets everything, here and on the phone. Used when someone signs out. */
    fun clear(context: Context) {
        name = ""; primaryHex = ""; accentHex = ""
        poBox = ""; street = ""; email = ""; phone = ""
        logo = null; logoBase64 = ""
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

'''+a,1)
    a='        if (doc.logoBase64 != logoBase64) {\n'
    assert s.count(a)==1, "Brand: logo anchor"
    s=s.replace(a,'        if (doc.logoBase64 != logoBase64 || (logo == null && doc.logoBase64.isNotBlank())) {\n',1)
    open(p,'w').write(s)
p=b+'MainActivity.kt'
s=open(p).read()
if 'Brand.clear(' not in s:
    a='''                    Brand.name = ""; Brand.primaryHex = ""; Brand.accentHex = ""
                    Brand.poBox = ""; Brand.street = ""; Brand.email = ""; Brand.phone = ""
                    Brand.logo = null
                    applicationContext.getSharedPreferences("brand_cache", android.content.Context.MODE_PRIVATE).edit().clear().apply()
'''
    assert s.count(a)==1, "MainActivity: reset anchor"
    s=s.replace(a,'                    Brand.clear(applicationContext)\n',1)
    open(p,'w').write(s)
print("ok")
P
echo "Done. Next: git status --short, then commit and push."
