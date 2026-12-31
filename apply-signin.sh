#!/bin/bash
# Three-step sign-in: email, facility code (only when needed), password. Run from ~/SamilliMed after extracting.
set -e
python3 - <<'P'
p='app/src/main/java/org/samillimed/app/ui/facility/FacilitySetupLink.kt'
s=open(p).read()
if 'Change facility' in s:
    a='''        Text(
            text = if (saved == null) "Main facility" else "Facility: ${saved.projectId}",
            color = c.textMuted,
            fontSize = 11.sp,
        )
'''
    assert s.count(a)==1, "FacilitySetupLink: label anchor"
    s=s.replace(a,'',1)
    a='            TextButton(onClick = { open = true }) { Text("Change facility", fontWeight = FontWeight.Bold) }\n'
    assert s.count(a)==1, "FacilitySetupLink: button anchor"
    s=s.replace(a,'',1)
    open(p,'w').write(s)
print("ok")
P
echo "Done. Next: git status --short, then commit and push."
