#!/bin/bash
# Connect to a facility without restarting the app. Run from ~/SamilliMed after extracting (needs signin-s1 applied).
set -e
python3 - <<'P'
b='app/src/main/java/org/samillimed/app/data/'
p=b+'facility/FacilityConnection.kt'
s=open(p).read()
if 'fun reconnect' not in s:
    a='import com.google.firebase.FirebaseOptions\n'
    assert s.count(a)==1, "FacilityConnection: import anchor"
    s=s.replace(a,a+'import androidx.compose.runtime.getValue\nimport androidx.compose.runtime.mutableStateOf\nimport androidx.compose.runtime.setValue\n',1)
    a='    @Volatile\n    private var custom = false\n'
    assert s.count(a)==1, "FacilityConnection: custom anchor"
    s=s.replace(a,a+'''
    /** Goes up each time the phone switches facility, so screens that hold the sign-in start afresh. */
    var version by mutableStateOf(0)
        private set
''',1)
    a='    /** The facility\'s own project when one is saved, otherwise the built-in one. */\n'
    assert s.count(a)==1, "FacilityConnection: app anchor"
    s=s.replace(a,'''    /** Switches to whatever is saved now (or the built-in project) without restarting the app. Only while signed out. */
    fun reconnect(context: Context) {
        val app = context.applicationContext
        FirebaseApp.getApps(app).firstOrNull { it.name == APP_NAME }?.let { runCatching { it.delete() } }
        val settings = saved(app)
        if (settings == null) {
            custom = false
        } else {
            FirebaseApp.initializeApp(
                app,
                FirebaseOptions.Builder()
                    .setProjectId(settings.projectId)
                    .setApplicationId(settings.appId)
                    .setApiKey(settings.apiKey)
                    .build(),
                APP_NAME,
            )
            custom = true
        }
        version += 1
    }

'''+a,1)
    open(p,'w').write(s)
p=b+'auth/AuthController.kt'
s=open(p).read()
if 'FacilityConnection.version' not in s:
    a='    val auth = remember { FacilityScope.auth() }\n'
    assert s.count(a)==1, "AuthController: auth anchor"
    s=s.replace(a,'    val version = org.samillimed.app.data.facility.FacilityConnection.version\n    val auth = remember(version) { FacilityScope.auth() }\n',1)
    a='    var user by remember { mutableStateOf(auth.currentUser) }\n'
    assert s.count(a)==1, "AuthController: user anchor"
    s=s.replace(a,'    var user by remember(auth) { mutableStateOf(auth.currentUser) }\n',1)
    open(p,'w').write(s)
print("ok")
P
echo "Done. Next: git status --short, then commit and push."
