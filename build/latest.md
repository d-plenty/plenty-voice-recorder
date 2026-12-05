# build: failure

- commit: 773813a4ba9797ec1728636a480a5d2070746503
- ref: v0.5
- run: https://github.com/plentysoftware/plenty-voice-recorder/actions/runs/47527118512
- time: 2026-12-05T14:03:05Z

## Errors
```
e: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/app/src/main/kotlin/org/plentysoftware/recorder/Player.kt:40:26 Return type of 'fun onEvents(player: Player, events: Player.Events): Boolean' is not a subtype of the return type of the overridden member 'fun onEvents(p0: Player, p1: Player.Events): Unit' defined in 'androidx.media3.common.Player.Listener'.

> Task :app:buildCMakeRelease[armeabi-v7a]
gradle/actions: Writing build results to /home/runner/work/_temp/.gradle-actions/build-results/__run-1796479074605.json

--
FAILURE: Build failed with an exception.

* What went wrong:
Execution failed for task ':app:compileFossDebugKotlin' (registered by plugin 'com.android.internal.application').
> A failure occurred while executing org.jetbrains.kotlin.compilerRunner.btapi.BuildToolsApiCompilationWork
   > Kotlin compiler: RETURN_TYPE_MISMATCH_ON_OVERRIDE
       Kotlin compiler error
         Return type of 'fun onEvents(player: Player, events: Player.Events): Boolean' is not a subtype of the return type of the overridden member 'fun onEvents(p0: Player, p1: Player.Events): Unit' defined in 'androidx.media3.common.Player.Listener'.
```
## End of the log
```
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:409:29 'class Im : Any, ContactsContract.CommonDataKinds.CommonColumns, ContactsContract.DataColumnsWithJoins' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:409:32 'static field CUSTOM_PROTOCOL: String' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:413:69 'class Im : Any, ContactsContract.CommonDataKinds.CommonColumns, ContactsContract.DataColumnsWithJoins' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:413:72 'static field CONTENT_ITEM_TYPE: String' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:417:60 'class Im : Any, ContactsContract.CommonDataKinds.CommonColumns, ContactsContract.DataColumnsWithJoins' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:418:59 'class Im : Any, ContactsContract.CommonDataKinds.CommonColumns, ContactsContract.DataColumnsWithJoins' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:418:62 'static field PROTOCOL: String' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:419:63 'class Im : Any, ContactsContract.CommonDataKinds.CommonColumns, ContactsContract.DataColumnsWithJoins' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:419:66 'static field CUSTOM_PROTOCOL: String' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:1040:84 'class Im : Any, ContactsContract.CommonDataKinds.CommonColumns, ContactsContract.DataColumnsWithJoins' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:1040:87 'static field CONTENT_ITEM_TYPE: String' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:1049:62 'class Im : Any, ContactsContract.CommonDataKinds.CommonColumns, ContactsContract.DataColumnsWithJoins' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:1049:65 'static field CONTENT_ITEM_TYPE: String' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:1050:47 'class Im : Any, ContactsContract.CommonDataKinds.CommonColumns, ContactsContract.DataColumnsWithJoins' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:1051:47 'class Im : Any, ContactsContract.CommonDataKinds.CommonColumns, ContactsContract.DataColumnsWithJoins' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:1051:50 'static field PROTOCOL: String' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:1052:47 'class Im : Any, ContactsContract.CommonDataKinds.CommonColumns, ContactsContract.DataColumnsWithJoins' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:1052:50 'static field CUSTOM_PROTOCOL: String' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:1182:50 'static fun getBitmap(p0: ContentResolver!, p1: Uri!): Bitmap!' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:1342:62 'class Im : Any, ContactsContract.CommonDataKinds.CommonColumns, ContactsContract.DataColumnsWithJoins' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:1342:65 'static field CONTENT_ITEM_TYPE: String' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:1343:47 'class Im : Any, ContactsContract.CommonDataKinds.CommonColumns, ContactsContract.DataColumnsWithJoins' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:1344:47 'class Im : Any, ContactsContract.CommonDataKinds.CommonColumns, ContactsContract.DataColumnsWithJoins' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:1344:50 'static field PROTOCOL: String' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:1345:47 'class Im : Any, ContactsContract.CommonDataKinds.CommonColumns, ContactsContract.DataColumnsWithJoins' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/ContactsHelper.kt:1345:50 'static field CUSTOM_PROTOCOL: String' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/Converters.kt:41:34 Condition is always 'false'.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/LocalContactsHelper.kt:21:97 Unchecked cast of 'MutableList<Contact?>' to 'ArrayList<Contact>'.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/LocalContactsHelper.kt:78:46 'static fun getBitmap(p0: ContentResolver!, p1: Uri!): Bitmap!' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/LocalContactsHelper.kt:150:67 Unchecked cast of 'MutableList<Long?>' to 'ArrayList<Long>'.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/MyContextWrapper.kt:25:26 'constructor(p0: String!): Locale' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/MyContextWrapper.kt:38:71 'field locale: Locale!' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/MyContextWrapper.kt:44:16 'field locale: Locale!' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/SimpleContactsHelper.kt:333:38 'fun getDrawable(p0: Int): Drawable!' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/SimpleContactsHelper.kt:385:22 'fun into(p0: Int, p1: Int): FutureTarget<Bitmap!>!' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/VcfExporter.kt:141:25 'class Im : Any, ContactsContract.CommonDataKinds.CommonColumns, ContactsContract.DataColumnsWithJoins' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/VcfExporter.kt:141:28 'static field PROTOCOL_AIM: Int' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/VcfExporter.kt:142:25 'class Im : Any, ContactsContract.CommonDataKinds.CommonColumns, ContactsContract.DataColumnsWithJoins' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/VcfExporter.kt:142:28 'static field PROTOCOL_YAHOO: Int' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/VcfExporter.kt:143:25 'class Im : Any, ContactsContract.CommonDataKinds.CommonColumns, ContactsContract.DataColumnsWithJoins' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/VcfExporter.kt:143:28 'static field PROTOCOL_MSN: Int' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/VcfExporter.kt:144:25 'class Im : Any, ContactsContract.CommonDataKinds.CommonColumns, ContactsContract.DataColumnsWithJoins' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/VcfExporter.kt:144:28 'static field PROTOCOL_ICQ: Int' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/VcfExporter.kt:145:25 'class Im : Any, ContactsContract.CommonDataKinds.CommonColumns, ContactsContract.DataColumnsWithJoins' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/VcfExporter.kt:145:28 'static field PROTOCOL_SKYPE: Int' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/VcfExporter.kt:146:25 'class Im : Any, ContactsContract.CommonDataKinds.CommonColumns, ContactsContract.DataColumnsWithJoins' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/VcfExporter.kt:146:28 'static field PROTOCOL_GOOGLE_TALK: Int' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/VcfExporter.kt:147:25 'class Im : Any, ContactsContract.CommonDataKinds.CommonColumns, ContactsContract.DataColumnsWithJoins' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/VcfExporter.kt:147:28 'static field PROTOCOL_QQ: Int' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/VcfExporter.kt:148:25 'class Im : Any, ContactsContract.CommonDataKinds.CommonColumns, ContactsContract.DataColumnsWithJoins' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/VcfExporter.kt:148:28 'static field PROTOCOL_JABBER: Int' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/helpers/VcfExporter.kt:171:66 'static fun getBitmap(p0: ContentResolver!, p1: Uri!): Bitmap!' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/interfaces/ItemMoveCallback.kt:23:40 'val adapterPosition: Int' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/interfaces/ItemMoveCallback.kt:23:64 'val adapterPosition: Int' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/models/SimpleContact.kt:68:38 'static fun compare(p0: String!, p1: String!): Boolean' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/models/SimpleContact.kt:88:38 'static fun compare(p0: String!, p1: String!): Boolean' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/models/contacts/Contact.kt:242:34 'static fun compare(p0: String!, p1: String!): Boolean' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/models/contacts/Contact.kt:261:38 'static fun compare(p0: String!, p1: String!): Boolean' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/views/FingerprintTab.kt:22:35 'constructor(): Handler' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/views/MyRecyclerView.kt:20:37 'constructor(): Handler' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/views/MyRecyclerView.kt:232:23 'val adapterPosition: Int' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/views/RenamePatternTab.kt:135:24 Java type mismatch: inferred type is 'Date?', but 'Date' was expected.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/views/bottomactionmenu/BottomActionMenuItemPopup.kt:124:35 'val defaultDisplay: Display!' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/views/bottomactionmenu/BottomActionMenuItemPopup.kt:124:50 'val width: Int' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/views/bottomactionmenu/BottomActionMenuView.kt:144:35 'val defaultDisplay: Display!' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/fossify/commons/views/bottomactionmenu/BottomActionMenuView.kt:144:50 'val width: Int' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/plentysoftware/connect/ConnectJoinActivity.kt:222:32 'fun announceForAccessibility(p0: CharSequence!): Unit' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/plentysoftware/connect/ConnectJoinActivity.kt:235:32 'fun announceForAccessibility(p0: CharSequence!): Unit' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/plentysoftware/connect/FamilyContacts.kt:301:24 Unnecessary non-null assertion (!!) on a non-null receiver of type 'JsonObject'.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/plentysoftware/settings/ColourDialog.kt:54:13 'lateinit' is unnecessary: definitely initialized in constructors.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/plentysoftware/settings/ColourDialog.kt:55:13 'lateinit' is unnecessary: definitely initialized in constructors.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/plentysoftware/settings/ColourDialog.kt:56:13 'lateinit' is unnecessary: definitely initialized in constructors.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/plentysoftware/settings/ColourDialog.kt:57:13 'lateinit' is unnecessary: definitely initialized in constructors.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/plentysoftware/settings/PlentySettingsScreen.kt:402:30 'var isChecked: Boolean' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/plentysoftware/ui/PlentyUi.kt:328:30 'var isChecked: Boolean' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/plentysoftware/welcome/PlentyWelcome.kt:335:20 'fun announceForAccessibility(p0: CharSequence!): Unit' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/plentysoftware/welcome/PlentyWelcome.kt:357:32 'fun announceForAccessibility(p0: CharSequence!): Unit' is deprecated. Deprecated in Java.
w: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/org/plentysoftware/welcome/PlentyWelcome.kt:417:32 'fun announceForAccessibility(p0: CharSequence!): Unit' is deprecated. Deprecated in Java.

> Task :plenty-apps:commons:compileDebugJavaWithJavac
> Task :plenty-apps:commons:compressDebugJavaRes
> Task :plenty-apps:commons:bundleLibCompileToJarDebug
> Task :plenty-apps:commons:bundleLibRuntimeToJarDebug
> Task :plenty-apps:commons:bundleLibRuntimeToDirDebug
> Task :app:mergeLibDexFossDebug
> Task :app:configureCMakeRelease[armeabi-v7a]
> Task :app:processFossDebugResources

> Task :app:compileFossDebugKotlin FAILED
e: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/app/src/main/kotlin/org/plentysoftware/recorder/Player.kt:40:26 Return type of 'fun onEvents(player: Player, events: Player.Events): Boolean' is not a subtype of the return type of the overridden member 'fun onEvents(p0: Player, p1: Player.Events): Unit' defined in 'androidx.media3.common.Player.Listener'.

> Task :app:buildCMakeRelease[armeabi-v7a]
gradle/actions: Writing build results to /home/runner/work/_temp/.gradle-actions/build-results/__run-1796479074605.json

[Incubating] Problems report is available at: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/build/reports/problems/problems-report.html

FAILURE: Build failed with an exception.

* What went wrong:
Execution failed for task ':app:compileFossDebugKotlin' (registered by plugin 'com.android.internal.application').
> A failure occurred while executing org.jetbrains.kotlin.compilerRunner.btapi.BuildToolsApiCompilationWork
   > Kotlin compiler: RETURN_TYPE_MISMATCH_ON_OVERRIDE
       Kotlin compiler error
         Return type of 'fun onEvents(player: Player, events: Player.Events): Boolean' is not a subtype of the return type of the overridden member 'fun onEvents(p0: Player, p1: Player.Events): Unit' defined in 'androidx.media3.common.Player.Listener'.
         Location: /home/runner/work/plenty-voice-recorder/plenty-voice-recorder/app/src/main/kotlin/org/plentysoftware/recorder/Player.kt:40

* Try:
> Run with --stacktrace option to get the stack trace.
> Run with --info or --debug option to get more log output.
> Run with --scan to get full insights from a Build Scan (powered by Develocity).
> Get more help at https://help.gradle.org.

Deprecated Gradle features were used in this build, making it incompatible with Gradle 10.

You can use '--warning-mode all' to show the individual deprecation warnings and determine if they come from your own scripts or plugins.

For more on this, please refer to https://docs.gradle.org/9.8.2/userguide/command_line_interface.html#sec:command_line_warnings in the Gradle documentation.

BUILD FAILED in 5m 11s
55 actionable tasks: 55 executed
```
