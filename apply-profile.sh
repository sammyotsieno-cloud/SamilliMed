#!/bin/bash
# Profiles for everyone. Run from ~/SamilliMed after extracting. Needs passwords-s10 applied first.
set -e
python3 - <<'P'
b='app/src/main/java/org/samillimed/app/'
# 1. profile fields
p=b+'data/facility/UserProfile.kt'
s=open(p).read()
if 'licenceNo' not in s:
    a='    val active: Boolean = true,\n)'
    assert a in s, "UserProfile: anchor not found"
    s=s.replace(a,'    val active: Boolean = true,\n    val phone: String = "",\n    val jobTitle: String = "",\n    val licenceNo: String = "",\n)',1)
    open(p,'w').write(s)
# 2. rules version
p=b+'data/facility/FacilityProvisioner.kt'
s=open(p).read()
if 'RULES_VERSION = 3' in s:
    s=s.replace('RULES_VERSION = 3','RULES_VERSION = 4',1); open(p,'w').write(s)
# 3. "My profile" tile above "Change password"
p=b+'ui/book/RoomPage.kt'
s=open(p).read()
if 'ProfileDialog' not in s:
    a='                    var showChangePassword by remember { mutableStateOf(false) }\n'
    assert a in s, "RoomPage: apply apply-passwords.sh (s10) first"
    new='''                    var showProfile by remember { mutableStateOf(false) }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FunctionLine(
                            icon = LockIcon,
                            title = "My profile",
                            detail = "Your name, phone and job title",
                            tag = null,
                            accent = accent,
                            modifier = Modifier.weight(1f),
                            onClick = { showProfile = true },
                        )
                        repeat(columns - 1) { Spacer(Modifier.weight(1f)) }
                    }
                    if (showProfile) ProfileDialog(onDismiss = { showProfile = false })
'''
    s=s.replace(a,new+a,1)
    imp='import org.samillimed.app.ui.auth.ChangePasswordDialog\n'
    assert imp in s
    s=s.replace(imp,imp+'import org.samillimed.app.ui.auth.ProfileDialog\n',1)
    open(p,'w').write(s)
P
rm -f apply-profile.sh
echo Applied.
