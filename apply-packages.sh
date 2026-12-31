#!/bin/bash
# Product packages. Run from ~/SamilliMed after extracting.
set -e
python3 - <<'P'
b='app/src/main/java/org/samillimed/app/'
p=b+'data/facility/FacilityProvisioner.kt'
s=open(p).read()
if 'RULES_VERSION = 5' in s:
    s=s.replace('RULES_VERSION = 5','RULES_VERSION = 6',1); open(p,'w').write(s)
else:
    assert 'RULES_VERSION = 6' in s, "FacilityProvisioner: RULES_VERSION is not 5 or 6"
p=b+'ui/access/StaffAccessScreen.kt'
s=open(p).read()
if 'ProductPackageCard' not in s:
    a='                TestDataCard()\n'
    assert s.count(a)==1, "StaffAccessScreen: TestDataCard anchor"
    s=s.replace(a,a+'                ProductPackageCard()\n',1)
    open(p,'w').write(s)
print("ok")
P
echo "Done. Next: git status --short, then commit and push."
