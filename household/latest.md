# household: cancelled

- commit: a80cc4fe12d09ce24506557e910d8c137688bf05
- ref: main
- run: https://github.com/d-plenty/plenty-voice-recorder/actions/runs/47114558355
- time: 2026-12-03T13:30:42Z

## Errors
```
```
## End of the log
```
To honour the JVM settings for this build a single-use Daemon process will be forked. For more on this, please refer to https://docs.gradle.org/9.8.2/userguide/gradle_daemon.html#sec:disabling_the_daemon in the Gradle documentation.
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

> Task :plenty-apps:commons:preBuild UP-TO-DATE
> Task :app:preBuild UP-TO-DATE
> Task :plenty-apps:commons:preDebugBuild UP-TO-DATE
> Task :app:preFossDebugBuild UP-TO-DATE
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
> Task :app:generateFossDebugGlobalSynthetics
> Task :plenty-apps:commons:parseDebugLocalResources
> Task :plenty-apps:commons:dataBindingMergeDependencyArtifactsDebug
> Task :plenty-apps:commons:generateDebugRFile
> Task :plenty-apps:commons:dataBindingGenBaseClassesDebug
> Task :plenty-apps:commons:generateDebugAssets UP-TO-DATE
> Task :plenty-apps:commons:javaPreCompileDebug
> Task :plenty-apps:commons:mergeDebugAssets
> Task :plenty-apps:commons:writeDebugAarMetadata
> Task :plenty-apps:commons:extractDeepLinksDebug
> Task :plenty-apps:commons:mapDebugSourceSetPaths

> Task :plenty-apps:commons:processDebugManifest
/home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/AndroidManifest.xml:43:5-45:31 Warning:
	uses-permission#android.permission.USE_BIOMETRIC was tagged at AndroidManifest.xml:43 to remove other declarations but no other declaration present
/home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/AndroidManifest.xml:47:5-49:31 Warning:
	uses-permission#${applicationId}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION was tagged at AndroidManifest.xml:47 to remove other declarations but no other declaration present
/home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/AndroidManifest.xml:52:5-54:31 Warning:
	uses-permission#com.samsung.android.providers.context.permission.WRITE_USE_APP_FEATURE_SURVEY was tagged at AndroidManifest.xml:52 to remove other declarations but no other declaration present
/home/runner/work/plenty-voice-recorder/plenty-voice-recorder/plenty-apps/commons/src/main/AndroidManifest.xml:81:9-84:57 Warning:
	activity#com.journeyapps.barcodescanner.CaptureActivity@android:screenOrientation was tagged at AndroidManifest.xml:81 to replace other declarations but no other declaration present

> Task :plenty-apps:commons:mergeDebugJniLibFolders
> Task :plenty-apps:commons:mergeDebugNativeLibs NO-SOURCE
> Task :plenty-apps:commons:copyDebugJniLibsProjectOnly
> Task :plenty-apps:commons:compileDebugLibraryResources
> Task :app:processFossDebugNavigationResources
> Task :app:parseFossDebugLocalResources
> Task :app:mergeFossDebugAssets
> Task :app:generateFossDebugRFile
> Task :app:compressFossDebugAssets
> Task :app:desugarFossDebugFileDependencies
> Task :app:checkFossDebugDuplicateClasses
> Task :app:checkFossDebugAarMetadata
> Task :app:mergeFossDebugResources
> Task :app:dataBindingGenBaseClassesFossDebug
> Task :app:mapFossDebugSourceSetPaths
> Task :app:compileFossDebugNavigationResources
> Task :app:createFossDebugCompatibleScreenManifests
> Task :app:extractDeepLinksFossDebug

> Task :app:processFossDebugMainManifest
/home/runner/work/plenty-voice-recorder/plenty-voice-recorder/app/src/main/AndroidManifest.xml Warning:
	uses-permission#com.samsung.android.providers.context.permission.WRITE_USE_APP_FEATURE_SURVEY was tagged at AndroidManifest.xml:0 to remove other declarations but no other declaration present

> Task :app:processFossDebugManifest
> Task :app:mergeFossDebugJniLibFolders
> Task :app:mergeFossDebugNativeLibs
> Task :app:validateSigningFossDebug
> Task :app:writeFossDebugAppMetadata
> Task :app:writeFossDebugSigningConfigVersions
> Task :app:processFossDebugManifestForPackage

> Task :app:stripFossDebugDebugSymbols
Unable to strip the following libraries, packaging them as they are: libandroidx.graphics.path.so. Run with --info option to learn more.

> Task :app:processFossDebugResources
> Task :app:mergeExtDexFossDebug
> Task :plenty-apps:commons:kspDebugKotlin
> Task :plenty-apps:commons:compileDebugKotlin
```
