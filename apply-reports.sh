#!/bin/bash
# PDF report builder. Run from ~/SamilliMed after extracting. Needs profile-s12 (rules v4) applied first.
set -e
python3 - <<'P'
b='app/src/main/java/org/samillimed/app/'
# 1. rules version 4 -> 5
p=b+'data/facility/FacilityProvisioner.kt'
s=open(p).read()
if 'RULES_VERSION = 4' in s:
    s=s.replace('RULES_VERSION = 4','RULES_VERSION = 5',1); open(p,'w').write(s)
else:
    assert 'RULES_VERSION = 5' in s, "FacilityProvisioner: RULES_VERSION is not 4 or 5"
# 2. a "PDF report" button in Reports
p=b+'ui/reports/ReportsHub.kt'
s=open(p).read()
if 'ReportBuilderScreen' not in s:
    a='    onTopSellers: () -> Unit,\n    onBack: () -> Unit,'
    assert s.count(a)==1, "ReportsHub: signature anchor"
    s=s.replace(a,'    onTopSellers: () -> Unit,\n    onBuild: () -> Unit,\n    onBack: () -> Unit,',1)
    a='                InvHeaderPill("Bills", onClick = onBills)'
    assert s.count(a)==1, "ReportsHub: header anchor"
    s=s.replace(a,'                InvHeaderPill("PDF report", onClick = onBuild)\n'+a,1)
    a='            onTopSellers = { page = 2 },\n'
    assert s.count(a)==1, "ReportsHub: call anchor"
    s=s.replace(a,a+'            onBuild = { page = 3 },\n',1)
    a='        else -> ReportsHub('
    assert s.count(a)==1, "ReportsHub: when anchor"
    s=s.replace(a,'        3 -> ReportBuilderScreen(\n            catalog = catalog,\n            onBack = { page = 0 },\n            modifier = modifier,\n        )\n'+a,1)
    open(p,'w').write(s)
print("ok")
P
echo "Done. Next: git status --short, then commit and push."
