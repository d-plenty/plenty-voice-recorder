# screens: failure

- commit: 645bfa1079e7c689cd772d01873c6cf527b42fb6
- ref: main
- run: https://github.com/d-plenty/plenty-voice-recorder/actions/runs/47054667800
- time: 2026-12-03T07:03:54Z

## Errors
```
e: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/family/plenty/settings/ConnectPage.kt:156:40 Unresolved reference 'choose'.
gradle/actions: Writing build results to /home/runner/work/_temp/.gradle-actions/build-results/__run-1796281365449.json

[Incubating] Problems report is available at: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/build/reports/problems/problems-report.html

FAILURE: Build failed with an exception.

* What went wrong:
Execution failed for task ':plenty-apps:commons:compileDebugKotlin' (registered by plugin 'com.android.internal.library').
> A failure occurred while executing org.jetbrains.kotlin.compilerRunner.btapi.BuildToolsApiCompilationWork
   > Kotlin compiler: UNRESOLVED_REFERENCE
       Kotlin compiler error
         Unresolved reference 'choose'.
         Location: /home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/family/plenty/settings/ConnectPage.kt:156

* Try:
> Run with --stacktrace option to get the stack trace.
```
## End of the log
```
Daemon will be stopped at the end of the build 
Type-safe project accessors is an incubating feature.

> Configure project :app
WARNING: The option setting 'android.enableJetifier=true' is deprecated.
The current default is 'false'.
It will be removed in version 10.0 of the Android Gradle plugin.
Add android.sync.suppressAgpWarnings=UNSUPPORTED_PROJECT_OPTION_USE to the gradle.properties file to suppress this warning.

> Configure project :plenty-apps:commons
WARNING: The option setting 'android.enableJetifier=true' is deprecated.
The current default is 'false'.
It will be removed in version 10.0 of the Android Gradle plugin.
Add android.sync.suppressAgpWarnings=UNSUPPORTED_PROJECT_OPTION_USE to the gradle.properties file to suppress this warning.

> Task :app:preBuild UP-TO-DATE
> Task :plenty-apps:commons:preBuild UP-TO-DATE
> Task :app:preFossDebugBuild UP-TO-DATE
> Task :plenty-apps:commons:preDebugBuild UP-TO-DATE
> Task :app:mergeFossDebugNativeDebugMetadata NO-SOURCE
> Task :plenty-apps:commons:generateDebugResources
> Task :app:dataBindingMergeDependencyArtifactsFossDebug
> Task :app:generateFossDebugResources
> Task :app:packageFossDebugResources
> Task :app:generateFossDebugBuildConfig
> Task :app:generateFossDebugAssets UP-TO-DATE
> Task :app:javaPreCompileFossDebug
> Task :plenty-apps:commons:packageDebugResources
> Task :plenty-apps:commons:processDebugNavigationResources
> Task :plenty-apps:commons:dataBindingMergeDependencyArtifactsDebug
> Task :plenty-apps:commons:generateDebugAssets UP-TO-DATE
> Task :plenty-apps:commons:mergeDebugAssets
> Task :plenty-apps:commons:javaPreCompileDebug
> Task :plenty-apps:commons:writeDebugAarMetadata
> Task :plenty-apps:commons:extractDeepLinksDebug
> Task :plenty-apps:commons:mapDebugSourceSetPaths
> Task :app:generateFossDebugGlobalSynthetics

> Task :plenty-apps:commons:processDebugManifest
/home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/AndroidManifest.xml:43:5-45:31 Warning:
	uses-permission#android.permission.USE_BIOMETRIC was tagged at AndroidManifest.xml:43 to remove other declarations but no other declaration present
/home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/AndroidManifest.xml:47:5-49:31 Warning:
	uses-permission#${applicationId}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION was tagged at AndroidManifest.xml:47 to remove other declarations but no other declaration present
/home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/AndroidManifest.xml:52:5-54:31 Warning:
	uses-permission#com.samsung.android.providers.context.permission.WRITE_USE_APP_FEATURE_SURVEY was tagged at AndroidManifest.xml:52 to remove other declarations but no other declaration present
/home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/AndroidManifest.xml:81:9-84:57 Warning:
	activity#com.journeyapps.barcodescanner.CaptureActivity@android:screenOrientation was tagged at AndroidManifest.xml:81 to replace other declarations but no other declaration present

> Task :plenty-apps:commons:parseDebugLocalResources
> Task :plenty-apps:commons:mergeDebugJniLibFolders
> Task :plenty-apps:commons:compileDebugLibraryResources
> Task :plenty-apps:commons:dataBindingGenBaseClassesDebug
> Task :plenty-apps:commons:mergeDebugNativeLibs NO-SOURCE
> Task :plenty-apps:commons:copyDebugJniLibsProjectOnly
> Task :plenty-apps:commons:generateDebugRFile
> Task :app:processFossDebugNavigationResources
> Task :app:parseFossDebugLocalResources
> Task :app:mergeFossDebugAssets
> Task :app:generateFossDebugRFile
> Task :app:compressFossDebugAssets
> Task :app:mergeFossDebugResources
> Task :app:checkFossDebugDuplicateClasses
> Task :app:dataBindingGenBaseClassesFossDebug
> Task :app:desugarFossDebugFileDependencies
> Task :app:mapFossDebugSourceSetPaths
> Task :app:checkFossDebugAarMetadata
> Task :app:compileFossDebugNavigationResources
> Task :app:createFossDebugCompatibleScreenManifests
> Task :app:extractDeepLinksFossDebug

> Task :app:processFossDebugMainManifest
/home/runner/work/plenty-voice-recorder/plenty-voice-recorder/app/src/main/AndroidManifest.xml Warning:
	uses-permission#com.samsung.android.providers.context.permission.WRITE_USE_APP_FEATURE_SURVEY was tagged at AndroidManifest.xml:0 to remove other declarations but no other declaration present

> Task :app:processFossDebugManifest
> Task :app:mergeFossDebugJniLibFolders
> Task :app:processFossDebugManifestForPackage
> Task :app:mergeFossDebugNativeLibs

> Task :app:stripFossDebugDebugSymbols
Unable to strip the following libraries, packaging them as they are: libandroidx.graphics.path.so. Run with --info option to learn more.

> Task :app:processFossDebugResources
> Task :app:validateSigningFossDebug
> Task :app:writeFossDebugAppMetadata
> Task :app:writeFossDebugSigningConfigVersions
> Task :app:mergeExtDexFossDebug
> Task :plenty-apps:commons:kspDebugKotlin

> Task :plenty-apps:commons:compileDebugKotlin FAILED
w: The argument '-Xcontext-parameters' is redundant for the current language version 2.4.
e: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/family/plenty/settings/ConnectPage.kt:156:40 Unresolved reference 'choose'.
gradle/actions: Writing build results to /home/runner/work/_temp/.gradle-actions/build-results/__run-1796281365449.json

[Incubating] Problems report is available at: file:///home/runner/work/plenty-voice-recorder/plenty-voice-recorder/build/reports/problems/problems-report.html

FAILURE: Build failed with an exception.

* What went wrong:
Execution failed for task ':plenty-apps:commons:compileDebugKotlin' (registered by plugin 'com.android.internal.library').
> A failure occurred while executing org.jetbrains.kotlin.compilerRunner.btapi.BuildToolsApiCompilationWork
   > Kotlin compiler: UNRESOLVED_REFERENCE
       Kotlin compiler error
         Unresolved reference 'choose'.
         Location: /home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/kotlin/family/plenty/settings/ConnectPage.kt:156

* Try:
> Run with --stacktrace option to get the stack trace.
> Run with --info or --debug option to get more log output.
> Run with --scan to get full insights from a Build Scan (powered by Develocity).
> Get more help at https://help.gradle.org.

Deprecated Gradle features were used in this build, making it incompatible with Gradle 10.

You can use '--warning-mode all' to show the individual deprecation warnings and determine if they come from your own scripts or plugins.

For more on this, please refer to https://docs.gradle.org/9.8.2/userguide/command_line_interface.html#sec:command_line_warnings in the Gradle documentation.

BUILD FAILED in 1m 10s
49 actionable tasks: 49 executed
```
