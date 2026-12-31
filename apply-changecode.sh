#!/bin/bash
# Change a facility's code. Run from ~/SamilliMed after extracting.
set -e
python3 - <<'P'
p='app/src/main/java/org/samillimed/app/ui/access/FacilitiesCard.kt'
s=open(p).read()
if 'ChangeCodeDialog' not in s:
    a='        var resetting by remember { mutableStateOf<FacilityDirectory.Entry?>(null) }\n'
    assert s.count(a)==1, "FacilitiesCard: resetting anchor"
    s=s.replace(a,a+'        var changing by remember { mutableStateOf<FacilityDirectory.Entry?>(null) }\n',1)
    a='                    TextButton(onClick = { resetting = e }) { Text("Reset password") }\n'
    assert s.count(a)==1, "FacilitiesCard: button anchor"
    s=s.replace(a,a+'                    TextButton(onClick = { changing = e }) { Text("Change code") }\n',1)
    a='        resetting?.let { ResetPasswordDialog(it, onClose = { resetting = null }) }\n'
    assert s.count(a)==1, "FacilitiesCard: dialog anchor"
    s=s.replace(a,a+'        changing?.let { ChangeCodeDialog(it, onClose = { changing = null }) }\n',1)
    open(p,'w').write(s)
print("ok")
P
echo "Done. Next: git status --short, then commit and push."
