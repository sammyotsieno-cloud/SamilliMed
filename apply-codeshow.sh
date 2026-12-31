#!/bin/bash
# Administrators can see their facility's code. Run from ~/SamilliMed after extracting (needs changecode-c1 applied).
set -e
python3 - <<'P'
b='app/src/main/java/org/samillimed/app/ui/access/'
p=b+'FacilitiesCard.kt'
s=open(p).read()
if 'FacilityCodeSync' not in s:
    a='                                withContext(Dispatchers.IO) { FacilityProvisioner.publishRules(context, token, e.settings.projectId) }\n'
    assert s.count(a)==1, "FacilitiesCard: publishRules anchor"
    s=s.replace(a,'''                                withContext(Dispatchers.IO) {
                                    FacilityProvisioner.publishRules(context, token, e.settings.projectId)
                                    runCatching { org.samillimed.app.data.facility.FacilityCodeSync.write(token, e.settings.projectId, e.code) }
                                }
''',1)
    a='if (c2 != null) { code = c2; created = admins; stage = Stage.Done } else'
    assert s.count(a)==1, "FacilitiesCard: register anchor"
    s=s.replace(a,'if (c2 != null) { code = c2; created = admins; stage = Stage.Done; scope.launch(Dispatchers.IO) { runCatching { org.samillimed.app.data.facility.FacilityCodeSync.write(t, p.projectId, c2) } } } else',1)
    open(p,'w').write(s)
p=b+'StaffAccessScreen.kt'
s=open(p).read()
if 'FacilityCodeCard' not in s:
    a='                TestDataCard()\n'
    assert s.count(a)==1, "StaffAccessScreen: anchor"
    s=s.replace(a,a+'                FacilityCodeCard()\n',1)
    open(p,'w').write(s)
print("ok")
P
echo "Done. Next: git status --short, then commit and push."
